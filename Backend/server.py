import sys
import os
os.environ["OPENBLAS_NUM_THREADS"] = "1"
os.environ["OMP_NUM_THREADS"] = "1"
# Ez a beállítás megakadályozza az OpenBLAS NUMA-memóriakezelési kísérleteit, ami szintén okozhat hibát.
os.environ["OPENBLAS_NUMA_AFFINITY"] = "0"



# Hozzáadjuk a 'lib' mappát a Python keresési útvonalához
sys.path.append(os.path.abspath(os.path.join(os.path.dirname(__file__), 'lib')))

from flask import Flask, request, jsonify
import cv2
import numpy as np
import mediapipe as mp
from mediapipe.tasks import python
from mediapipe.tasks.python import vision

app = Flask(__name__)

# --- MediaPipe Tasks API: HandLandmarker inicializálás ---
MODEL_PATH = os.path.join(os.path.dirname(__file__), 'hand_landmarker.task')

if not os.path.exists(MODEL_PATH):
    raise FileNotFoundError(
        f"Hiányzó modellfájl: {MODEL_PATH}\n"
        "Töltsd le: https://storage.googleapis.com/mediapipe-models/"
        "hand_landmarker/hand_landmarker/float16/1/hand_landmarker.task"
    )

base_options = python.BaseOptions(model_asset_path=MODEL_PATH)
options = vision.HandLandmarkerOptions(
    base_options=base_options,
    num_hands=2,                          # legacy: max_num_hands
    min_hand_detection_confidence=0.5,
    min_tracking_confidence=0.5,
    running_mode=vision.RunningMode.IMAGE  # kép alapú feldolgozás
)
detector = vision.HandLandmarker.create_from_options(options)


@app.route('/predict', methods=['POST'])
def predict_sign():
    if 'image' not in request.files:
        return jsonify({'status': 'error', 'message': 'Nincs kép feltöltve'}), 400

    file = request.files['image']
    img_bytes = np.frombuffer(file.read(), np.uint8)
    frame = cv2.imdecode(img_bytes, cv2.IMREAD_COLOR)

    if frame is None:
        return jsonify({'status': 'error', 'message': 'Érvénytelen képfájl'}), 400

    # BGR -> RGB, majd numpy -> mp.Image
    rgb_frame = cv2.cvtColor(frame, cv2.COLOR_BGR2RGB)
    mp_image = mp.Image(image_format=mp.ImageFormat.SRGB, data=rgb_frame)

    # Detektálás
    detection_result = detector.detect(mp_image)

    if detection_result.hand_landmarks:
        num_hands = len(detection_result.hand_landmarks)
        result_text = f"{num_hands} kéz érzékelve a szerveren!"
        hand_detected = True
    else:
        result_text = "Nem látszódik kéz"
        hand_detected = False

    # A válasz JSON séma VÁLTOZATLAN — a frontendet nem kell módosítani!
    return jsonify({
        'status': 'success',
        'prediction': result_text,
        'hand_detected': hand_detected
    })


if __name__ == '__main__':
    app.run(host='0.0.0.0', port=5000, debug=True, use_reloader=False)