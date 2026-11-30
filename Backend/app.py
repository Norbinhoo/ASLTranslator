import os
import sys

# --- Környezeti változók MÉG a numpy / mediapipe import ELŐTT ---
os.environ.setdefault("OPENBLAS_NUM_THREADS", "1")
os.environ.setdefault("OMP_NUM_THREADS", "1")
os.environ.setdefault("OPENBLAS_NUMA_AFFINITY", "0")

BASE_DIR = os.path.dirname(os.path.abspath(__file__))
sys.path.append(os.path.join(BASE_DIR, "lib"))

import logging
from logging.handlers import RotatingFileHandler

from flask import Flask, jsonify, request
from werkzeug.exceptions import HTTPException, RequestEntityTooLarge

from config import Config
from routes.sign_routes import sign_bp, init_sign_routes
from services.model_service import HandLandmarkerService

logger = logging.getLogger(__name__)

_logging_configured = False


def setup_logging() -> None:
    """Egyszer futó logging beállítás: konzol + forgó fájl."""
    global _logging_configured
    if _logging_configured:
        return

    os.makedirs(Config.LOG_DIR, exist_ok=True)
    root = logging.getLogger()
    root.setLevel(Config.LOG_LEVEL)

    formatter = logging.Formatter(Config.LOG_FORMAT, Config.LOG_DATE_FORMAT)

    console = logging.StreamHandler(sys.stdout)
    console.setFormatter(formatter)
    root.addHandler(console)

    file_handler = RotatingFileHandler(
        Config.LOG_FILE,
        maxBytes=Config.LOG_MAX_BYTES,
        backupCount=Config.LOG_BACKUP_COUNT,
        encoding="utf-8",
    )
    file_handler.setFormatter(formatter)
    root.addHandler(file_handler)

    _logging_configured = True
    logger.info("Logging inicializálva (fájl: %s)", Config.LOG_FILE)


def create_app() -> Flask:
    setup_logging()
    app = Flask(__name__)
    app.config.from_object(Config)
    app.config["MAX_CONTENT_LENGTH"] = Config.MAX_CONTENT_LENGTH

    # --- Modell szolgáltatás inicializálás ---
    service = HandLandmarkerService(Config)
    try:
        service.init_detector()
    except Exception:
        logger.exception("Nem sikerült inicializálni a HandLandmarker-t.")
        raise

    # --- Blueprint regisztrálás ---
    init_sign_routes(service)
    app.register_blueprint(sign_bp)

    # --- Kérés / válasz logolás ---
    @app.before_request
    def _log_request():
        logger.info(
            "→ %s %s (kliens: %s)",
            request.method, request.path, request.remote_addr,
        )

    @app.after_request
    def _log_response(response):
        logger.info(
            "← %s %s [%d]",
            request.method, request.path, response.status_code,
        )
        return response

    # --- Hibakezelők (mindig JSON válasz) ---
    @app.errorhandler(RequestEntityTooLarge)
    def _handle_too_large(e):
        logger.warning("A feltöltött fájl mérete meghaladja a limitet.")
        return jsonify({"status": "error", "message": "A feltöltött fájl túl nagy."}), 413

    @app.errorhandler(404)
    def _handle_not_found(e):
        return jsonify({"status": "error", "message": "Az erőforrás nem található."}), 404

    @app.errorhandler(405)
    def _handle_method_not_allowed(e):
        return jsonify({"status": "error", "message": "Nem engedélyezett HTTP metódus."}), 405

    @app.errorhandler(Exception)
    def _handle_unexpected(e):
        if isinstance(e, HTTPException):
            return jsonify({"status": "error", "message": e.description}), e.code
        logger.exception("Nem kezelt szerverhiba: %s", e)
        return jsonify({"status": "error", "message": "Belső szerverhiba."}), 500

    return app


if __name__ == "__main__":
    logger.info("=== Backend indítás ===")
    app = create_app()
    logger.info("Szerver figyel: http://%s:%d", Config.HOST, Config.PORT)
    app.run(
        host=Config.HOST,
        port=Config.PORT,
        debug=Config.DEBUG,
        use_reloader=Config.USE_RELOADER,
    )