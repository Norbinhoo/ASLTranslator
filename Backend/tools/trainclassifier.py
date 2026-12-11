import argparse
import os

import joblib
import pandas as pd
from sklearn.ensemble import RandomForestClassifier
from sklearn.metrics import accuracy_score, classification_report
from sklearn.model_selection import StratifiedGroupKFold


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--csv", default="dataset.csv")
    ap.add_argument("--out", default="gesture_model.pkl")
    args = ap.parse_args()

    if not os.path.exists(args.csv):
        print(f"Hiba: nincs {args.csv}. Előbb futtasd a video_dataset_generator.py-t!")
        return

    df = pd.read_csv(args.csv)
    y, groups = df["label"], df["video"]
    X = df.drop(columns=["label", "video"])
    print(f"{len(df)} minta, {y.nunique()} szó, {groups.nunique()} videó")
    print(df.groupby("label")["video"].nunique().to_string(), "\n")

    splitter = StratifiedGroupKFold(n_splits=5, shuffle=True, random_state=42)
    tr, te = next(splitter.split(X, y, groups))
    clf = RandomForestClassifier(n_estimators=200, n_jobs=-1, random_state=42)
    clf.fit(X.iloc[tr], y.iloc[tr])
    pred = clf.predict(X.iloc[te])
    print(f"Pontosság ismeretlen videókon: {accuracy_score(y.iloc[te], pred) * 100:.1f}%\n")
    print(classification_report(y.iloc[te], pred, zero_division=0))

    final = RandomForestClassifier(n_estimators=200, n_jobs=-1, random_state=42)
    final.fit(X, y)                       # a végleges modell az összes adatból tanul
    joblib.dump(final, args.out)
    print(f"Mentve: {args.out}")


if __name__ == "__main__":
    main()