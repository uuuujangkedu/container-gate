# ContainerGate OCR Backend (PocketBase + Planner Web Board)

Backend PocketBase berjalan via Docker Compose di `127.0.0.1:8090` dan dipublikasikan lewat Caddy HTTPS pada `https://gate.rilah.site`.

## 1. DNS Setup

Tambahkan DNS **A Record** pada domain `rilah.site`:

| Type | Host / Name | Value | Proxy |
|------|-------------|-------|-------|
| A | `gate` | `16.178.91.110` | DNS only / Proxied |

Setelah DNS aktif, Caddy otomatis menerbitkan sertifikat TLS Let's Encrypt untuk `https://gate.rilah.site`.

## 2. Deploy di VPS `rilah`

```bash
cd ~/containergate-backend
docker compose up -d --build
docker compose logs -f pocketbase
```

Cek health endpoint lokal:

```bash
curl -s http://127.0.0.1:8090/api/health
```

## 3. Membuat Akun Superuser & Tim (Officer / Planner)

Buat atau perbarui akun superuser PocketBase:

```bash
docker compose exec pocketbase /pb/pocketbase superuser upsert admin@gate.rilah.site 'GantiPasswordKuat123!'
```

Masuk ke dashboard admin di `https://gate.rilah.site/_/` lalu buka koleksi **`users`** untuk menambah 3-5 akun tim:

- Isi `email`, `password`, `name` (nama petugas/planner), dan `role` (`officer` atau `planner`).
- Centang `verified` agar akun langsung aktif.

## 4. Konfigurasi Caddy (`/etc/caddy/Caddyfile`)

```caddy
gate.rilah.site {
    reverse_proxy 127.0.0.1:8090 {
        flush_interval -1
    }

    header {
        -Server
        Strict-Transport-Security "max-age=31536000; includeSubDomains"
        X-Content-Type-Options "nosniff"
        X-Frame-Options "SAMEORIGIN"
        Referrer-Policy "strict-origin-when-cross-origin"
    }
}
```

> `flush_interval -1` memastikan SSE real-time (`/api/realtime`) langsung dikirim ke Planner Web Board tanpa buffering.

Reload Caddy setelah mengubah konfigurasi:

```bash
sudo caddy validate --config /etc/caddy/Caddyfile
sudo systemctl reload caddy
```
