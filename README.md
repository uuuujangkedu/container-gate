# ContainerGate OCR

Sistem pencatatan gerbang kontainer berbasis OCR offline (Android) yang tersinkronisasi secara real-time ke PocketBase & Planner Web Board.

## Struktur Monorepo

```text
container-gate/
├── backend/       # PocketBase Docker Compose, pb_migrations/, dan Planner Web Board (pb_public/)
└── android-app/   # Aplikasi Android Kotlin + Jetpack Compose + CameraX + ML Kit + Room + WorkManager
```

## Fitur Utama

- **VPS Backend (PocketBase + Docker Compose):** Skema otomatis via `pb_migrations/` (`users`, `gate_transactions`, `container_items`), penyimpanan foto, autentikasi tim, dan SSE real-time.
- **Planner Web Board (`backend/pb_public/`):** Login sesi persisten, tabel live real-time dengan notifikasi suara, toggle "Sudah Diinput", 1-click copy Nopol & No. Kontainer, modal Lightbox zoom + unduh foto asli, filter tanggal/shift/status, dan export CSV (UTF-8 BOM).
- **Android Native App (`com.containergate.ocr`):**
  - 100% offline-first (CameraX, ML Kit OCR bundled, Room DB, penyimpanan foto terisolasi `.nomedia` tanpa watermark).
  - Parser ISO 6346 dengan penggabungan baris horizontal (mengatasi palang pintu vertikal) & validasi check digit, serta parser TNKB Indonesia.
  - Dukungan truk combo (1 atau 2 kontainer), edit penuh termasuk jam transaksi, sinkronisasi otomatis via `WorkManager`, hybrid share ke WhatsApp, dan export CSV shift.

## Build & Uji Android

```bash
cd android-app
./gradlew testDebugUnitTest assembleDebug
```

## Deploy Backend

Lihat panduan lengkap di [`backend/README.md`](./backend/README.md).
