import io
import unittest
from types import SimpleNamespace

from flask import Flask

from routes.sign_routes import init_sign_routes, sign_bp
from services.model_service import HandLandmarkerService


class FakeModelService(HandLandmarkerService):
    def __init__(self):
        self.config = SimpleNamespace(
            ALLOWED_EXTENSIONS={"png", "jpg", "jpeg", "bmp", "webp"}
        )
        self.results = []

    def process_image_bytes(self, image_bytes, client_id):
        return self.results.pop(0)


class SignRouteTests(unittest.TestCase):
    def setUp(self):
        self.model = FakeModelService()
        init_sign_routes(self.model)
        self.app = Flask(__name__)
        self.app.register_blueprint(sign_bp)
        self.client = self.app.test_client()

    def post_prediction(self, filename="frame.jpg"):
        return self.client.post(
            "/predict",
            data={
                "image": (io.BytesIO(b"image-bytes"), filename),
                "session": "test-session",
            },
            content_type="multipart/form-data",
        )

    def test_stable_prediction_is_returned_without_optional_features(self):
        self.model.results = [
            {"prediction": "No", "confidence": 0.9, "stable": True},
        ]

        response = self.post_prediction()

        self.assertEqual(response.status_code, 200)
        self.assertEqual(
            response.get_json(),
            {
                "status": "success",
                "prediction": "No",
                "confidence": 0.9,
                "stable": True,
            },
        )

    def test_unstable_prediction_is_pending(self):
        self.model.results = [
            {"prediction": "Mozdulat gyűjtése...", "confidence": 0.0, "stable": False},
        ]

        response = self.post_prediction()

        self.assertEqual(response.status_code, 200)
        self.assertEqual(response.get_json()["status"], "pending")
        self.assertFalse(response.get_json()["stable"])

    def test_no_hand_response_is_not_pending(self):
        self.model.results = [
            {"prediction": "Nem található kéz", "confidence": 0.0, "stable": False},
        ]

        response = self.post_prediction()

        self.assertEqual(response.status_code, 200)
        self.assertEqual(response.get_json()["status"], "success")
        self.assertEqual(response.get_json()["prediction"], "Nem található kéz")

    def test_missing_image_is_rejected(self):
        response = self.client.post("/predict", data={})

        self.assertEqual(response.status_code, 400)

    def test_unsupported_image_extension_is_rejected(self):
        response = self.post_prediction("frame.gif")

        self.assertEqual(response.status_code, 400)


if __name__ == "__main__":
    unittest.main()
