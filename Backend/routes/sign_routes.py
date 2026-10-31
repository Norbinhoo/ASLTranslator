import logging

from flask import Blueprint, jsonify, request

from services.model_service import (
    HandLandmarkerService,
    ServiceError,
    ValidationError,
)

logger = logging.getLogger(__name__)

sign_bp = Blueprint("sign", __name__)

# Injektált szolgáltatás-példány (az app.py-ban inicializálva)
_service: HandLandmarkerService | None = None


def init_sign_routes(service: HandLandmarkerService) -> None:
    """Az app indításakor átadja az inicializált service példányt."""
    global _service
    _service = service
    logger.debug("sign_routes inicializálva.")


def _allowed_extension(filename: str, allowed: set[str]) -> bool:
    if "." not in filename:
        return False
    return filename.rsplit(".", 1)[1].lower() in allowed


# ---------------------------------------------------------------------- #
# POST /api/predict  (és legacy: /predict)
# ---------------------------------------------------------------------- #
@sign_bp.route("/api/predict", methods=["POST"])
@sign_bp.route("/predict", methods=["POST"])
def predict_sign():
    if _service is None:
        logger.error("A model service nincs injektálva a route-ba.")
        return jsonify({"status": "error", "message": "A modell szolgáltatás nem elérhető."}), 503

    if "image" not in request.files:
        return jsonify({"status": "error", "message": "Nincs 'image' kulcs a feltöltésben."}), 400

    file = request.files["image"]
    if not file or file.filename == "":
        return jsonify({"status": "error", "message": "Üres fájlnév."}), 400

    if not _allowed_extension(file.filename, _service.config.ALLOWED_EXTENSIONS):
        return jsonify({"status": "error", "message": "Nem támogatott fájltípus."}), 400

    try:
        image_bytes = file.read()
        result = _service.process_image_bytes(image_bytes)
    except ValidationError as exc:
        logger.warning("Érvénytelen kérés: %s", exc)
        return jsonify({"status": "error", "message": str(exc)}), 400
    except ServiceError as exc:
        logger.exception("Szolgáltatás hiba a predikció során")
        return jsonify({"status": "error", "message": str(exc)}), 500

    return jsonify({"status": "success", **result}), 200


# ---------------------------------------------------------------------- #
# GET /api/health
# ---------------------------------------------------------------------- #
@sign_bp.route("/api/health", methods=["GET"])
def health():
    return jsonify({"status": "ok"}), 200