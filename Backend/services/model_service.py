import os

# --- Fontos: MÉG a numpy / mediapipe import ELŐTT állítjuk be ---
os.environ.setdefault("OPENBLAS_NUM_THREADS", "1")
os.environ.setdefault("OMP_NUM_THREADS", "1")
os.environ.setdefault("OPENBLAS_NUMA_AFFINITY", "0")

import logging
import threading

import cv2
import numpy as np
import mediapipe as mp
from mediapipe.tasks import python
from mediapipe.tasks.python import vision

logger = logging.getLogger(__name__)


# --- Saját kivétel hierarchia (a route-ok ez alapján döntenek HTTP kódról) ---
class ServiceError(Exception):
    """Általános szolgáltatás-hiba (500)."""


class ValidationError(ServiceError):
    """Kliens-oldali (input) hiba (400)."""


class DetectionError(ServiceError):
    """Modell / feldolgozási hiba (500)."""


class HandLandmarkerService:
    """A MediaPipe HandLandmarker életciklusát és a gesztus-logikát fogja össze."""

    def __init__(self, config):
        self.config = config
        self._detector = None
        # A MediaPipe Tasks detector nem feltétlen thread-safe,
        # ezért sorosítjuk a hívásokat.
        self._lock = threading.Lock()

    # ------------------------------------------------------------------ #
    # Lifecycle
    # ------------------------------------------------------------------ #
    def init_detector(self) -> None:
        model_path = self.config.MODEL_PATH
        if not os.path.exists(model_path):
            raise FileNotFoundError(
                f"Hiányzó modellfájl: {model_path}\n"
                f"Töltsd le innen: {self.config.MODEL_DOWNLOAD_URL}"
            )

        base_options = python.BaseOptions(model_asset_path=model_path)
        options = vision.HandLandmarkerOptions(
            base_options=base_options,
            num_hands=self.config.NUM_HANDS,
            min_hand_detection_confidence=self.config.MIN_HAND_DETECTION_CONFIDENCE,
            min_tracking_confidence=self.config.MIN_TRACKING_CONFIDENCE,
            running_mode=vision.RunningMode.IMAGE,
        )
        self._detector = vision.HandLandmarker.create_from_options(options)
        logger.info("HandLandmarker inicializálva (modell: %s)", model_path)

    @property
    def detector(self):
        if self._detector is None:
            raise DetectionError("A HandLandmarker nincs inicializálva.")
        return self._detector

    # ------------------------------------------------------------------ #
    # Gesztus klasszifikáció
    # ------------------------------------------------------------------ #
    def classify_gesture(self, hand_landmarks) -> str:
        wrist = hand_landmarks[0]
        finger_tips = [8, 12, 16, 20]      # mutató, középső, gyűrűs, kisujj
        finger_bases = [5, 9, 13, 17]
        extended = 0
        ratio = self.config.FINGER_EXTEND_RATIO

        for tip_idx, base_idx in zip(finger_tips, finger_bases):
            tip = hand_landmarks[tip_idx]
            base = hand_landmarks[base_idx]
            tip_to_wrist = ((tip.x - wrist.x) ** 2 + (tip.y - wrist.y) ** 2) ** 0.5
            base_to_wrist = ((base.x - wrist.x) ** 2 + (base.y - wrist.y) ** 2) ** 0.5
            if tip_to_wrist > base_to_wrist * ratio:
                extended += 1

        if extended == 0:
            return "Jel: Zárt ököl (pl. 'A' vagy 'S')"
        if extended >= 3:
            return "Jel: Nyitott tenyér / Ujjak kinyújtva"
        return f"Jel: Részben nyitott ({extended} ujj)"

    # ------------------------------------------------------------------ #
    # Teljes pipeline (kép bytes -> eredmény dict)
    # ------------------------------------------------------------------ #
    def process_image_bytes(self, image_bytes: bytes) -> dict:
        if not image_bytes:
            raise ValidationError("Üres képfájl.")

        img_array = np.frombuffer(image_bytes, np.uint8)
        frame = cv2.imdecode(img_array, cv2.IMREAD_COLOR)
        if frame is None:
            raise ValidationError("Érvénytelen vagy nem olvasható képfájl.")

        rgb = cv2.cvtColor(frame, cv2.COLOR_BGR2RGB)
        mp_image = mp.Image(image_format=mp.ImageFormat.SRGB, data=rgb)

        try:
            with self._lock:
                result = self.detector.detect(mp_image)
        except Exception as exc:
            logger.exception("MediaPipe detektálási hiba")
            raise DetectionError("Hiba a kéz detektálása közben.") from exc

        landmarks_data = []
        prediction_text = "Nem látszódik kéz"
        hand_detected = False

        if result.hand_landmarks:
            hand_detected = True
            for hand in result.hand_landmarks:
                landmarks_data.append(
                    [{"x": lm.x, "y": lm.y, "z": lm.z} for lm in hand]
                )
            try:
                prediction_text = self.classify_gesture(result.hand_landmarks[0])
            except Exception:
                logger.exception("Hiba a gesztus klasszifikáció során")
                prediction_text = "Ismeretlen jel"

        logger.info(
            "Predikció kész | hand_detected=%s | kezek=%d | eredmény=%r",
            hand_detected, len(landmarks_data), prediction_text,
        )

        return {
            "prediction": prediction_text,
            "hand_detected": hand_detected,
            "landmarks": landmarks_data,
        }