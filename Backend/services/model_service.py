import cv2
import numpy as np
import mediapipe as mp
from mediapipe.tasks import python
from mediapipe.tasks.python import vision
import joblib
import logging
import os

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

    def init_detector(self):
        """Betölti a MediaPipe Task API-t és a saját gépi tanulási modellt (.pkl)."""
        # Útvonalak kinyerése a Config-ból vagy alapértelmezett értékek használata
        model_path = getattr(self.config, "MODEL_PATH", "gesture_model.pkl")
        task_path = getattr(self.config, "TASK_PATH", "hand_landmarker.task")

        # 1. MediaPipe Task API (HandLandmarker) betöltése
        if not os.path.exists(task_path):
            logger.error(f"A MediaPipe task fájl nem található: {task_path}")
            raise FileNotFoundError(f"A task fájl nem található: {task_path}")

        try:
            base_options = python.BaseOptions(model_asset_path=task_path)
            options = vision.HandLandmarkerOptions(
                base_options=base_options,
                num_hands=1,
                running_mode=vision.RunningMode.IMAGE
            )
            self.detector = vision.HandLandmarker.create_from_options(options)
            logger.info("MediaPipe HandLandmarker sikeresen betöltve!")
        except Exception as e:
            logger.error(f"Hiba a MediaPipe detektor betöltésekor: {e}")
            raise

        # 2. A saját betanított gépi tanulási modell betöltése (.pkl)
        if not os.path.exists(model_path):
            logger.error(f"A modell fájl nem található: {model_path}")
            raise FileNotFoundError(f"A modell fájl nem található: {model_path}")

        try:
            self.classifier_model = joblib.load(model_path)
            logger.info("Gesture ML modell (.pkl) sikeresen betöltve!")
        except Exception as e:
            logger.error(f"Nem sikerült betölteni a gesture modellt: {e}")
            raise

    def process_image_bytes(self, image_bytes: bytes) -> dict:
        """Feldolgozza a képbájtokat, futtatja a MediaPipe-ot és a ML modellt."""
        if self.detector is None or self.classifier_model is None:
            raise ServiceError("A modell vagy a MediaPipe detektor nem áll rendelkezésre a szerveren.")

        # Bájtok konvertálása OpenCV képpé
        nparr = np.frombuffer(image_bytes, np.uint8)
        img = cv2.imdecode(nparr, cv2.IMREAD_COLOR)

        if img is None:
            raise ValidationError("Nem sikerült dekódolni a képet. Hibás vagy sérült fájl.")

        # Kép előkészítése a MediaPipe-nak
        image_rgb = cv2.cvtColor(img, cv2.COLOR_BGR2RGB)
        mp_image = mp.Image(image_format=mp.ImageFormat.SRGB, data=image_rgb)

        # Detektálás futtatása
        detection_result = self.detector.detect(mp_image)

        if not detection_result.hand_landmarks:
            return {"prediction": "Nem található kéz", "confidence": 0.0}

        # Koordináták kinyerése az első felismert kézből (21 pont * 3 = 63 érték)
        hand_landmarks = detection_result.hand_landmarks[0]
        row = []
        for lm in hand_landmarks:
            row.extend([lm.x, lm.y, lm.z])

        # Predikció futtatása a kinyert koordinátákon
        try:
            prediction = self.classifier_model.predict([row])
            detected_label = prediction[0]
            
            # Konfidencia (bizonyosság) lekérése, ha a modell támogatja
            confidence = 1.0
            if hasattr(self.classifier_model, "predict_proba"):
                probs = self.classifier_model.predict_proba([row])
                confidence = float(np.max(probs))

            logger.info(f"Felismerve: {detected_label} (Bizonyosság: {confidence:.2f})")
            return {"prediction": detected_label, "confidence": confidence}
            
        except Exception as e:
            logger.exception("Hiba történt a RandomForest predikció során")
            raise ServiceError(f"Predikciós hiba: {str(e)}")