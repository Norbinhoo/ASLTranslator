import logging
import os
import threading
import time
from collections import Counter, deque

import cv2
import joblib
import mediapipe as mp
import numpy as np
from mediapipe.tasks import python
from mediapipe.tasks.python import vision

from services.hand_features import landmarks_to_row

logger = logging.getLogger(__name__)


class ServiceError(Exception):
    """Általános szerver-/szolgáltatásbeli hiba."""
    pass


class ValidationError(Exception):
    """A kliens által küldött adatok hibája (pl. hibás kép)."""
    pass


class HandLandmarkerService:
    def __init__(self, config):
        self.config = config
        self.detector = None
        self.classifier_model = None
        self.sequence_length = 1
        self._lock = threading.Lock()
        self._history = {}   # kliens -> utolsó predikciók (simításhoz)
        self._frame_history = {}  # kliens -> utolsó kézjellemzők (mozdulatablakhoz)

    def init_detector(self):
        model_path = getattr(self.config, "MODEL_PATH", "gesture_model.pkl")
        task_path = getattr(self.config, "TASK_PATH", "hand_landmarker.task")

        if not os.path.exists(task_path):
            raise FileNotFoundError(f"A task fájl nem található: {task_path}")
        base_options = python.BaseOptions(model_asset_path=task_path)
        options = vision.HandLandmarkerOptions(
            base_options=base_options,
            num_hands=1,
            running_mode=vision.RunningMode.IMAGE,
        )
        self.detector = vision.HandLandmarker.create_from_options(options)
        logger.info("MediaPipe HandLandmarker sikeresen betöltve!")

        if not os.path.exists(model_path):
            raise FileNotFoundError(f"A modell fájl nem található: {model_path}")
        self.classifier_model = joblib.load(model_path)
        n = getattr(self.classifier_model, "n_features_in_", None)
        if n is not None:
            if n < 63 or n % 63 != 0:
                raise ValueError(f"A modell {n} jellemzőt vár; 63 jellemző/képkocka szükséges.")
            self.sequence_length = n // 63
        logger.info("Gesture ML modell betöltve. Szavak: %s",
                    list(getattr(self.classifier_model, "classes_", [])))
        logger.info("Modellablak: %d képkocka", self.sequence_length)

    # ------------------------------------------------------------------ #
    def _smooth(self, client_id, label, conf):
        """Az utolsó N képkocka szavazata: egy kép bizonytalan, sok kép már megbízható."""
        n = getattr(self.config, "SMOOTH_FRAMES", 15)
        min_votes = getattr(self.config, "SMOOTH_MIN", 6)
        reset_s = getattr(self.config, "SMOOTH_RESET_SECONDS", 1.5)
        now = time.time()
        hist = self._history.setdefault(client_id, deque(maxlen=n))
        if hist and now - hist[-1][2] > reset_s:   # hosszú szünet után újrakezdjük
            hist.clear()
        hist.append((label, conf, now))

        votes = Counter(l for l, _, _ in hist)
        winner, count = votes.most_common(1)[0]
        mean_conf = float(np.mean([c for l, c, _ in hist if l == winner]))
        share = count / len(hist)
        return {
            "prediction": winner,
            "confidence": mean_conf * share,
            "stable": len(hist) >= min_votes and share >= 0.5,
        }

    def process_image_bytes(self, image_bytes: bytes, client_id: str = "default") -> dict:
        if self.detector is None or self.classifier_model is None:
            raise ServiceError("A modell vagy a MediaPipe detektor nem áll rendelkezésre a szerveren.")

        img = cv2.imdecode(np.frombuffer(image_bytes, np.uint8), cv2.IMREAD_COLOR)
        if img is None:
            raise ValidationError("Nem sikerült dekódolni a képet. Hibás vagy sérült fájl.")

        h, w = img.shape[:2]
        if max(h, w) > 960:
            scale = 960.0 / max(h, w)
            img = cv2.resize(img, (int(w * scale), int(h * scale)))

        rgb = cv2.cvtColor(img, cv2.COLOR_BGR2RGB)
        mp_image = mp.Image(image_format=mp.ImageFormat.SRGB, data=rgb)
        with self._lock:
            result = self.detector.detect(mp_image)

            if not result.hand_landmarks:
                self._history.pop(client_id, None)
                self._frame_history.pop(client_id, None)
                return {"prediction": "Nem található kéz", "confidence": 0.0, "stable": False}

            side = result.handedness[0][0].category_name
            row = landmarks_to_row(result.hand_landmarks[0], side)
            model_row = row

            if self.sequence_length > 1:
                now = time.time()
                frames = self._frame_history.setdefault(
                    client_id, deque(maxlen=self.sequence_length)
                )
                reset_s = getattr(self.config, "SMOOTH_RESET_SECONDS", 1.5)
                if frames and now - frames[-1][1] > reset_s:
                    frames.clear()
                    self._history.pop(client_id, None)
                frames.append((row, now))
                if len(frames) < self.sequence_length:
                    return {
                        "prediction": "Mozdulat gyűjtése...",
                        "confidence": 0.0,
                        "stable": False,
                    }
                model_row = [value for frame, _ in frames for value in frame]

            try:
                probs = self.classifier_model.predict_proba([model_row])[0]
                i = int(np.argmax(probs))
                label, conf = str(self.classifier_model.classes_[i]), float(probs[i])
            except Exception as e:
                logger.exception("Hiba történt a predikció során")
                raise ServiceError(f"Predikciós hiba: {str(e)}")

            out = self._smooth(client_id, label, conf)
        out["raw_prediction"] = label
        out["raw_confidence"] = conf
        logger.info("Felismerve: %s (simított: %s, stabil: %s)", label, out["prediction"], out["stable"])
        return out
