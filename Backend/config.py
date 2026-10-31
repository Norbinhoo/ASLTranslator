import os

BASE_DIR = os.path.dirname(os.path.abspath(__file__))


class Config:
    # --- Szerver ---
    HOST = "0.0.0.0"
    PORT = 5000
    DEBUG = True
    USE_RELOADER = False
    MAX_CONTENT_LENGTH = 16 * 1024 * 1024  # 16 MB

    # --- Feltöltés ---
    ALLOWED_EXTENSIONS = {"png", "jpg", "jpeg", "bmp", "webp"}

    # --- Modell ---
    MODEL_FILENAME = "hand_landmarker.task"
    MODEL_PATH = "gesture_model.pkl"
    TASK_PATH = "hand_landmarker.task"
    MODEL_DOWNLOAD_URL = (
        "https://storage.googleapis.com/mediapipe-models/"
        "hand_landmarker/hand_landmarker/float16/1/hand_landmarker.task"
    )
    NUM_HANDS = 2
    MIN_HAND_DETECTION_CONFIDENCE = 0.5
    MIN_TRACKING_CONFIDENCE = 0.5

    # --- Gestus küszöb ---
    FINGER_EXTEND_RATIO = 1.15

    # --- Lib keresési útvonal ---
    LIB_DIR = os.path.join(BASE_DIR, "lib")

    # --- Logolás ---
    LOG_DIR = os.path.join(BASE_DIR, "logs")
    LOG_FILE = os.path.join(LOG_DIR, "backend.log")
    LOG_LEVEL = "INFO"
    LOG_FORMAT = "%(asctime)s | %(levelname)-8s | %(name)s | %(message)s"
    LOG_DATE_FORMAT = "%Y-%m-%d %H:%M:%S"
    LOG_MAX_BYTES = 5 * 1024 * 1024
    LOG_BACKUP_COUNT = 5