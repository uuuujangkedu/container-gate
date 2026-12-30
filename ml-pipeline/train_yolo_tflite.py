#!/usr/bin/env python3
"""
ContainerGate OCR — YOLO11n Object Detector Training & LiteRT (.tflite) Export

Classes (must match `DetectedLabel` in Android `GateObjectDetector.kt`):
    0: license_plate
    1: container_code
    2: iso_code

Usage (Google Colab T4 GPU or local CUDA PC):
    pip install ultralytics tensorflow
    python train_yolo_tflite.py --data ./roboflow_export/data.yaml --epochs 80
"""

import argparse
import shutil
from pathlib import Path


def main():
    parser = argparse.ArgumentParser(description="Train YOLO11n gate detector and export to TFLite")
    parser.add_argument("--data", required=True, help="Path to YOLO data.yaml (3 classes: license_plate, container_code, iso_code)")
    parser.add_argument("--model", default="yolo11n.pt", help="Base Ultralytics model")
    parser.add_argument("--epochs", type=int, default=80, help="Training epochs")
    parser.add_argument("--imgsz", type=int, default=640, help="Input image size (must stay 640 for GateObjectDetector.kt)")
    parser.add_argument("--out", default="./containergate_detector.tflite", help="Output .tflite destination path")
    args = parser.parse_args()

    from ultralytics import YOLO

    model = YOLO(args.model)
    results = model.train(
        data=args.data,
        epochs=args.epochs,
        imgsz=args.imgsz,
        project="runs/containergate",
        name="yolo11n_gate",
        exist_ok=True,
    )

    best_pt = Path(results.save_dir) / "weights" / "best.pt"
    best_model = YOLO(str(best_pt))
    exported_path = Path(best_model.export(format="tflite", imgsz=args.imgsz, half=True))

    out_path = Path(args.out)
    out_path.parent.mkdir(parents=True, exist_ok=True)
    shutil.copy2(exported_path, out_path)
    print(f"\nExport selesai! Salin file ini ke Android assets:\n  {out_path} -> android-app/app/src/main/assets/containergate_detector.tflite")


if __name__ == "__main__":
    main()
