"""Közös jellemző-kinyerés: a tanításnál (video_dataset_generator) és a szerveren
(model_service) UGYANEZT a függvényt használjuk, így a kettő mindig egyezik."""
import numpy as np


def landmarks_to_row(landmarks, handedness_name: str = "Right"):
    """21 kézpont -> 63 szám.

    - csuklóhoz viszonyított koordináták (nem számít, hol van a kéz a képen)
    - a kéz méretére normalizálva (nem számít, milyen közel van a kamerához)
    - bal kezet tükrözzük jobbra (nem számít a tükrözött kép / balkezes jelelő)
    """
    pts = np.array([[lm.x, lm.y, lm.z] for lm in landmarks], dtype=np.float32)
    rel = pts - pts[0]
    scale = float(np.linalg.norm(pts[9, :2] - pts[0, :2]))  # csukló -> középső ujj töve
    if scale < 1e-6:
        scale = 1.0
    rel /= scale
    if handedness_name == "Left":
        rel[:, 0] *= -1.0
    return rel.ravel().tolist()
