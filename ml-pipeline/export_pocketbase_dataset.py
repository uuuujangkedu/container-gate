#!/usr/bin/env python3
"""
ContainerGate OCR — Active Learning Dataset Exporter & Accuracy Report

Downloads verified truck & container photos along with human-verified ground truth
and raw OCR telemetry from PocketBase, computes live Exact Match OCR accuracy, and
writes a clean dataset directory ready for Roboflow / CVAT / YOLO annotation.

Usage:
    python export_pocketbase_dataset.py \
        --url https://gate.rilah.site \
        --email planner@gate.rilah.site \
        --password "<PASSWORD_PLANNER_ANDA>" \
        --out ./dataset_export
"""

import argparse
import csv
import json
import os
import urllib.parse
import urllib.request
from pathlib import Path


def api_request(url: str, method: str = "GET", token: str = "", body: dict | None = None):
    headers = {"Accept": "application/json"}
    if token:
        headers["Authorization"] = token
    data = None
    if body is not None:
        headers["Content-Type"] = "application/json"
        data = json.dumps(body).encode("utf-8")
    req = urllib.request.Request(url, data=data, headers=headers, method=method)
    with urllib.request.urlopen(req, timeout=30) as resp:
        return json.loads(resp.read().decode("utf-8"))


def fetch_all_records(base_url: str, token: str, collection: str) -> list[dict]:
    items = []
    page = 1
    while True:
        url = f"{base_url}/api/collections/{collection}/records?page={page}&perPage=200"
        res = api_request(url, token=token)
        batch = res.get("items", [])
        items.extend(batch)
        if page >= res.get("totalPages", 1) or not batch:
            break
        page += 1
    return items


def download_file(url: str, dest: Path, token: str):
    if dest.exists() and dest.stat().st_size > 0:
        return
    req = urllib.request.Request(url, headers={"Authorization": token})
    with urllib.request.urlopen(req, timeout=30) as resp:
        dest.write_bytes(resp.read())


def main():
    parser = argparse.ArgumentParser(description="Export ContainerGate PocketBase dataset for ML training")
    parser.add_argument("--url", default="https://gate.rilah.site", help="PocketBase base URL")
    parser.add_argument("--email", required=True, help="Team user email")
    parser.add_argument("--password", required=True, help="Team user password")
    parser.add_argument("--out", default="./dataset_export", help="Output directory")
    parser.add_argument("--only-corrected", action="store_true", help="Export only samples where officer corrected OCR")
    args = parser.parse_args()

    base_url = args.url.rstrip("/")
    auth = api_request(
        f"{base_url}/api/collections/users/auth-with-password",
        method="POST",
        body={"identity": args.email, "password": args.password},
    )
    token = auth["token"]

    transactions = fetch_all_records(base_url, token, "gate_transactions")
    containers = fetch_all_records(base_url, token, "container_items")

    out_dir = Path(args.out)
    truck_dir = out_dir / "images" / "trucks"
    ctr_dir = out_dir / "images" / "containers"
    truck_dir.mkdir(parents=True, exist_ok=True)
    ctr_dir.mkdir(parents=True, exist_ok=True)

    # Accuracy metrics
    plate_with_raw = [t for t in transactions if t.get("raw_ocr_plate")]
    plate_exact = [t for t in plate_with_raw if not t.get("was_plate_corrected")]

    ctr_with_raw = [c for c in containers if c.get("raw_ocr_container")]
    ctr_exact = [c for c in ctr_with_raw if not c.get("was_container_corrected")]

    print("=== OCR TELEMETRY REPORT ===")
    print(f"Total transactions : {len(transactions)}")
    if plate_with_raw:
        acc = (len(plate_exact) / len(plate_with_raw)) * 100.0
        print(f"Plate exact match  : {len(plate_exact)}/{len(plate_with_raw)} ({acc:.1f}%)")
    print(f"Total containers   : {len(containers)}")
    if ctr_with_raw:
        acc = (len(ctr_exact) / len(ctr_with_raw)) * 100.0
        print(f"Container exact    : {len(ctr_exact)}/{len(ctr_with_raw)} ({acc:.1f}%)")

    manifest_rows = []

    for tx in transactions:
        photo = tx.get("truck_photo")
        if not photo:
            continue
        if args.only_corrected and not tx.get("was_plate_corrected"):
            continue
        fname = f"{tx['id']}_{photo}"
        dest = truck_dir / fname
        file_url = f"{base_url}/api/files/{tx['collectionId']}/{tx['id']}/{urllib.parse.quote(photo)}"
        download_file(file_url, dest, token)
        manifest_rows.append(
            {
                "kind": "truck",
                "record_id": tx["id"],
                "image_path": str(dest.relative_to(out_dir)).replace("\\", "/"),
                "ground_truth": tx.get("license_plate", ""),
                "iso_code": "",
                "raw_ocr": tx.get("raw_ocr_plate", ""),
                "was_corrected": bool(tx.get("was_plate_corrected")),
            }
        )

    for item in containers:
        photo = item.get("container_photo")
        if not photo:
            continue
        if args.only_corrected and not item.get("was_container_corrected"):
            continue
        fname = f"{item['id']}_{photo}"
        dest = ctr_dir / fname
        file_url = f"{base_url}/api/files/{item['collectionId']}/{item['id']}/{urllib.parse.quote(photo)}"
        download_file(file_url, dest, token)
        manifest_rows.append(
            {
                "kind": "container",
                "record_id": item["id"],
                "image_path": str(dest.relative_to(out_dir)).replace("\\", "/"),
                "ground_truth": item.get("container_number", ""),
                "iso_code": item.get("iso_code", ""),
                "raw_ocr": item.get("raw_ocr_container", ""),
                "was_corrected": bool(item.get("was_container_corrected")),
            }
        )

    csv_path = out_dir / "labels.csv"
    with csv_path.open("w", newline="", encoding="utf-8-sig") as f:
        writer = csv.DictWriter(
            f,
            fieldnames=["kind", "record_id", "image_path", "ground_truth", "iso_code", "raw_ocr", "was_corrected"],
        )
        writer.writeheader()
        writer.writerows(manifest_rows)

    print(f"Exported {len(manifest_rows)} labeled images -> {csv_path}")


if __name__ == "__main__":
    main()
