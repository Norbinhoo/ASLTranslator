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
    num_hands=2,
    min_hand_detection_confidence=0.5,
    min_tracking_confidence=0.5,
    running_mode=vision.RunningMode.IMAGE  # kép alapú feldolgozás
)
detector = vision.HandLandmarker.create_from_options(options)

print("Szerver sikeresen elindult az 5000-as porton", flush=True)

def classify_hand_gesture(hand_landmarks):
    """
    Többujjas szabályalapú vizsgálat:
    Ellenőrizzük a fontosabb ujjak (mutató, középső, gyűrűs, kisujj) 
    hegyének távolságát a csuklóhoz képest az alapízületeikhez viszonyítva.
    """
    wrist = hand_landmarks[0] # Csukló

    # Ujjhegyek indexei: mutató(8), középső(12), gyűrűs(16), kisujj(20)
    finger_tips = [8, 12, 16, 20]
    # Ujj alapízületek indexei: mutató(5), középső(9), gyűrűs(13), kisujj(17)
    finger_bases = [5, 9, 13, 17]

    extended_fingers = 0

    for tip_idx, base_idx in zip(finger_tips, finger_bases):
        tip = hand_landmarks[tip_idx]
        base = hand_landmarks[base_idx]

        # Távolság a csuklótól
        tip_to_wrist = ((tip.x - wrist.x)**2 + (tip.y - wrist.y)**2)**0.5
        base_to_wrist = ((base.x - wrist.x)**2 + (base.y - wrist.y)**2)**0.5

        # Ha az ujjhegy távolabb van a csuklótól, mint az alapízület, az ujj ki van nyújtva
        if tip_to_wrist > base_to_wrist * 1.15:
            extended_fingers += 1

    # Egyszerű szabályok alapján történő "felismerés"
    if extended_fingers == 0:
        return "Jel: Zárt ököl (pl. 'A' vagy 'S')"
    elif extended_fingers >= 3:
        return "Jel: Nyitott tenyér / Ujjak kinyújtva"
    else:
        return f"Jel: Részben nyitott ({extended_fingers} ujj)"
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

    landmarks_data = []
    prediction_text = "Nem látszódik kéz"
    hand_detected = False

    if detection_result.hand_landmarks:
        hand_detected = True
        for hand_landmarks in detection_result.hand_landmarks:
            single_hand = [{'x': lm.x, 'y': lm.y, 'z': lm.z} for lm in hand_landmarks]
            landmarks_data.append(single_hand)
        
        # ITT HÍVJUK MEG A KLASSZIFIKÁTORT ÉS MENTJÜK A EREDMÉNYT!
        prediction_text = classify_hand_gesture(detection_result.hand_landmarks[0])

    # Visszatérő JSON a koordinátákkal együtt
    return jsonify({
        'status': 'success',
        'prediction': prediction_text,
        'hand_detected': hand_detected,
        'landmarks': landmarks_data  # <--- Itt utaznak a 21 kulcspont koordinátái
    })


if __name__ == '__main__':
    app.run(host='0.0.0.0', port=5000, debug=True, use_reloader=False)