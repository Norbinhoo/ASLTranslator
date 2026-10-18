import sys
import os

##Hozzáadjuk a 'lib' mappát a Python keresési útvonalához
sys.path.append(os.path.abspath(os.path.join(os.path.dirname(__file__), 'lib')))

from flask import Flask, request, jsonify
import cv2
import numpy as np
import mediapipe as mp

app = Flask(__name__)

##Közvetlen elérés a MediaPipe Hands osztályához
mp_hands = mp.solutions.hands
hands = mp_hands.Hands(
    static_image_mode=False,
    max_num_hands=2,
    min_detection_confidence=0.5,
    min_tracking_confidence=0.5
)

@app.route('/predict', methods=['POST'])
def predict_sign():
    if 'image' not in request.files:
        return jsonify({'status': 'error', 'message': 'Nincs kép feltöltve'}), 400

    file = request.files['image']
    img_bytes = np.frombuffer(file.read(), np.uint8)
    frame = cv2.imdecode(img_bytes, cv2.IMREAD_COLOR)

    if frame is None:
        return jsonify({'status': 'error', 'message': 'Érvénytelen képfájl'}), 400

    image = cv2.cvtColor(frame, cv2.COLOR_BGR2RGB)
    results = hands.process(image)

    if results.multi_hand_landmarks:
        num_hands = len(results.multi_hand_landmarks)
        result_text = f"{num_hands} kéz érzékelve a szerveren!"
        hand_detected = True
    else:
        result_text = "Nem látszódik kéz"
        hand_detected = False

    return jsonify({
        'status': 'success',
        'prediction': result_text,
        'hand_detected': hand_detected
    })

if __name__ == '__main__':
    app.run(host='0.0.0.0', port=5000, debug=True)