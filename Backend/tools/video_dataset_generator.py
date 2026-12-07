"""Videókból 8 képkockás mozdulatablakokat tartalmazó dataset.csv készítése.

ÖNÁLLÓ változat: külön mappában fut, csak a hand_landmarker.task kell mellé.

Használat (abból a mappából, ahol a videók és a .task fájl van):
    python video_dataset_generator.py                     # a lenti VIDEOS lista
    python video_dataset_generator.py --folders videos_by_word
        (a mappa minden almappája = egy szó, pl. videos_by_word/Hello/*.mp4)

FONTOS: minden futásnál ÚJ dataset.csv készül (a régit felülírja), mert a régi,
nyers koordinátás sorok nem keverhetők az újakkal.
"""
import argparse
import math
import os

import cv2
import mediapipe as mp
import numpy as np
import pandas as pd
from mediapipe.tasks import python
from mediapipe.tasks.python import vision

# A hand_landmarker.task-ot a szkript mappájában vagy az aktuális mappában keressük
_HERE = os.path.dirname(os.path.abspath(__file__))
MODEL_PATH = next((p for p in (os.path.join(_HERE, "hand_landmarker.task"),
                               "hand_landmarker.task") if os.path.exists(p)),
                  os.path.join(_HERE, "hand_landmarker.task"))


# A tanítás és az Android kliens is 5 képkocka/másodperc ütemre van hangolva.
SEQUENCE_LENGTH = 8
DEFAULT_SAMPLE_FPS = 5.0

# FIGYELEM: ez a függvény PONTOSAN egyezzen a szerver services/hand_features.py-ával!
def landmarks_to_row(landmarks, handedness_name: str = "Right"):
    """21 kézpont -> 63 szám (csuklóhoz viszonyított, méretre normalizált, bal kéz tükrözve)."""
    pts = np.array([[lm.x, lm.y, lm.z] for lm in landmarks], dtype=np.float32)
    rel = pts - pts[0]
    scale = float(np.linalg.norm(pts[9, :2] - pts[0, :2]))
    if scale < 1e-6:
        scale = 1.0
    rel /= scale
    if handedness_name == "Left":
        rel[:, 0] *= -1.0
    return rel.ravel().tolist()
VIDEO_EXT = (".mp4", ".mov", ".avi", ".mkv", ".webm")

# (videó, címke) – ide írd be a saját videóidat, ha nem mappákat használsz
VIDEOS = [
    ("videos/hi.mp4", "Hi"),
    ("videos/Bad.mp4", "Bad"),
]


def create_detector():
    if not os.path.exists(MODEL_PATH):
        raise FileNotFoundError(f"Hiányzik: {MODEL_PATH}")
    return vision.HandLandmarker.create_from_options(vision.HandLandmarkerOptions(
        base_options=python.BaseOptions(model_asset_path=MODEL_PATH),
        running_mode=vision.RunningMode.VIDEO,
        num_hands=1,
        min_hand_detection_confidence=0.5,
        min_hand_presence_confidence=0.5,
        min_tracking_confidence=0.5,
    ))


def video_sequences(video_path, sample_fps, trim):
    """Egy videó -> átfedő, 8 képkockás mozdulatablakok."""
    cap = cv2.VideoCapture(video_path)
    if not cap.isOpened():
        print(f"  Hiba: nem nyitható meg: {video_path}")
        return [], 0, 0, 0
    fps = cap.get(cv2.CAP_PROP_FPS)
    if not fps or fps <= 0 or math.isnan(fps):
        fps = 30.0

    detector = create_detector()
    per_frame, i, last_ts = [], 0, -1
    sample_interval_ms = 1000.0 / sample_fps
    next_sample_ms = 0.0
    while True:
        ok, frame = cap.read()
        if not ok:
            break
        ts = int(i * 1000.0 / fps)
        i += 1
        if ts < next_sample_ms:
            continue
        next_sample_ms = ts + sample_interval_ms
        h, w = frame.shape[:2]
        if max(h, w) > 960:                       # nagy videók gyorsabb feldolgozása
            k = 960.0 / max(h, w)
            frame = cv2.resize(frame, (int(w * k), int(h * k)))
        if ts <= last_ts:
            ts = last_ts + 1
        last_ts = ts
        rgb = cv2.cvtColor(frame, cv2.COLOR_BGR2RGB)
        try:
            res = detector.detect_for_video(mp.Image(image_format=mp.ImageFormat.SRGB, data=rgb), ts)
        except Exception as e:
            print(f"  [!] képkocka kihagyva: {e}")
            per_frame.append(None)
            continue
        if res.hand_landmarks:
            side = res.handedness[0][0].category_name
            per_frame.append(landmarks_to_row(res.hand_landmarks[0], side))
        else:
            per_frame.append(None)
    cap.release()
    detector.close()

    idx = [k for k, r in enumerate(per_frame) if r is not None]
    if not idx:
        return [], len(per_frame), 0, 0
    active = idx[0], idx[-1]
    n = active[1] - active[0] + 1
    cut = int(n * trim)                            # a kéz felemelése/leengedése nem a jel
    lo, hi = active[0] + cut, active[1] - cut
    rows = [per_frame[k] for k in range(lo, hi + 1) if per_frame[k] is not None]
    sequences = [
        [value for row in rows[start:start + SEQUENCE_LENGTH] for value in row]
        for start in range(len(rows) - SEQUENCE_LENGTH + 1)
    ]
    return sequences, len(per_frame), len(idx), len(rows)


def find_videos(folder):
    out = []
    for root, _, files in os.walk(folder):
        out += [os.path.join(root, f) for f in sorted(files) if f.lower().endswith(VIDEO_EXT)]
    return out


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--folders", help="mappa, amelynek almappái a szavak (almappa neve = címke)")
    ap.add_argument("--max", type=int, default=0, help="legfeljebb ennyi videó szavanként (0 = mind)")
    ap.add_argument("--sample-fps", type=float, default=DEFAULT_SAMPLE_FPS,
                    help="a videóból másodpercenként ennyi képkockát mintázunk")
    ap.add_argument("--trim", type=float, default=0.0,
                    help="a jelelés elejéből/végéből levágott arány (alapértelmezés: nincs vágás)")
    ap.add_argument("--out", default="dataset.csv")
    args = ap.parse_args()
    if args.sample_fps <= 0:
        ap.error("--sample-fps értékének pozitívnak kell lennie")

    jobs = [] if args.folders else list(VIDEOS)
    if args.folders:
        if not os.path.isdir(args.folders):
            ap.error(f"A videómappa nem található: {args.folders}")
        for sub in sorted(os.listdir(args.folders)):
            d = os.path.join(args.folders, sub)
            if os.path.isdir(d):
                jobs += [(p, sub) for p in find_videos(d)]

    if not jobs:
        print("Nem található feldolgozható videó. Ellenőrizd a --folders útvonalat és a videófájlokat.")
        return

    data, per_label = [], {}
    for path, label in jobs:
        if args.max and per_label.get(label, 0) >= args.max:
            continue
        if not os.path.exists(path):
            print(f"Kihagyva (nincs fájl): {path}")
            continue
        rows, sampled_frames, detected_frames, retained_frames = video_sequences(
            path, args.sample_fps, args.trim
        )
        if not rows:
            if detected_frames == 0:
                reason = "a mintavételezett képkockákon nem talált kezet"
            else:
                reason = (
                    f"{detected_frames}/{sampled_frames} mintaképkockán talált kezet, "
                    f"a vágás után {retained_frames} maradt; legalább "
                    f"{SEQUENCE_LENGTH} kell"
                )
            print(f"Kihagyva ({reason}): {path}")
            continue
        for r in rows:
            data.append(r + [label, path])
        per_label[label] = per_label.get(label, 0) + 1
        print(f"OK: {path} -> {label} ({len(rows)} minta)")

    if not data:
        print("Nem készült adat; dataset.csv nem íródott. Ellenőrizd a kézészlelési számlálókat.")
        return
    cols = [
        f"t{t}_{a}{i}"
        for t in range(SEQUENCE_LENGTH)
        for i in range(21)
        for a in ("x", "y", "z")
    ] + ["label", "video"]
    pd.DataFrame(data, columns=cols).to_csv(args.out, index=False)
    print(f"\nKész: {args.out} ({len(data)} sor). Videók szavanként: {per_label}")


if __name__ == "__main__":
    main()