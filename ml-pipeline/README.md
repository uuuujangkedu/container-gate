# ContainerGate OCR — Machine Learning Pipeline

Proyek ini menggabungkan **ML On-Device (aktif langsung 100% offline)** dengan **Active Learning Pipeline** untuk melatih model deteksi objek khusus gerbang Anda.

## 1. Fitur ML yang Sudah Aktif Otomatis di Android (`v2.0.0-staging`)

- **Mode Kamera `Auto AI`:** Petugas cukup memotret 1–3 foto (atau ambil dari Galeri) tanpa perlu memilih slot Truk/Kontainer secara manual. `AutoPhotoClassifier` otomatis mengenali mana foto Truk, Kontainer 1, dan Kontainer 2.
- **Image Preprocessing Kontras + Sharpening (`OcrImagePreprocessor.kt`):** Otomatis menjalankan pass kedua pada foto gelap, silau, atau pintu kontainer berkarat bila pass pertama belum valid ISO 6346.
- **Probabilistic ISO 6346 Beam Search + Kamus 70+ Prefiks BIC (`ContainerIsoParser.kt`):** Otomatis memperbaiki 1–2 karakter tertukar secara visual (`0/O/D`, `1/I/L`, `5/S`, `8/B`, `6/G`, `C/G`, `U/V`, `4/9`) sampai digit cek ISO 6346 valid.
- **Memori Armada & Prefiks Lokal (`GateDao` + `LicensePlateParser.kt`):** Mempelajari nopol truk langganan dan prefiks pemilik kontainer yang sering lewat gerbang dari Room DB lokal.
- **Telemetri Active Learning (`raw_ocr_plate`, `was_plate_corrected`, `raw_ocr_container`, `was_container_corrected`):** Tercatat otomatis di PocketBase setiap kali petugas menyimpan transaksi.

## 2. Melatih Model Deteksi Objek Custom (`containergate_detector.tflite`)

Setelah terkumpul **500–1.500 foto lapangan asli** di VPS `rilah`:

### Langkah A — Export Dataset & Lihat Akurasi OCR
```bash
python export_pocketbase_dataset.py \
  --url https://gate.rilah.site \
  --email planner@gate.rilah.site \
  --password "<PASSWORD>" \
  --out ./dataset_export
```
(Gunakan `--only-corrected` jika ingin fokus melatih dari kasus yang paling sering dikoreksi petugas.)

### Langkah B — Anotasi 3 Kelas di Roboflow / CVAT / Label Studio
Buat 3 kelas dengan urutan indeks tepat berikut (sesuai `DetectedLabel` di `GateObjectDetector.kt`):
- `0`: `license_plate`
- `1`: `container_code`
- `2`: `iso_code`

Export dataset dalam format **YOLOv8 / YOLO11 (`data.yaml`)**.

### Langkah C — Training & Export ke LiteRT (`.tflite`)
```bash
pip install ultralytics tensorflow
python train_yolo_tflite.py --data ./roboflow_export/data.yaml --epochs 80
```

### Langkah D — Pasang Model ke Aplikasi Android
Salin `containergate_detector.tflite` ke:
```text
android-app/app/src/main/assets/containergate_detector.tflite
```
Build ulang APK (`./gradlew assembleDebug`). `GateObjectDetector.kt` (Google LiteRT) otomatis mendeteksi keberadaan file model tersebut, memotong (*crop*) kotak plat & kode kontainer secara presisi sebelum dikirim ke ML Kit OCR, dan tetap 100% offline.
