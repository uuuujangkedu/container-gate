/// <reference path="../pb_data/types.d.ts" />

// 1. Soft-delete a transaction into Tempat Sampah (retains record + photos for 30 days)
routerAdd(
  "POST",
  "/api/transactions/{id}/trash",
  (e) => {
    const authRecord = e.auth;
    if (!authRecord) {
      return e.json(401, { message: "Harus masuk terlebih dahulu." });
    }
    const role = String(authRecord.getString("role") || "officer").trim().toLowerCase();
    if (role === "guest") {
      return e.json(403, { message: "Mode Tamu hanya dapat melihat data." });
    }

    const txId = String(e.request.pathValue("id") || "").trim();
    let rec;
    try {
      rec = $app.findRecordById("gate_transactions", txId);
    } catch (_) {
      return e.json(404, { message: "Transaksi tidak ditemukan." });
    }

    const actor = String(authRecord.getString("name") || "").trim() || String(authRecord.email() || "").trim();
    rec.set("deleted_at", new Date().toISOString());
    rec.set("deleted_by", actor || "Pengguna");

    try {
      $app.save(rec);
    } catch (err) {
      return e.json(400, { message: "Gagal memindahkan ke Tempat Sampah: " + String(err) });
    }

    return e.json(200, {
      id: rec.id,
      deletedAt: rec.getString("deleted_at"),
      deletedBy: rec.getString("deleted_by"),
    });
  },
  $apis.requireAuth("users")
);

// 2. Admin: list all trashed transactions (Tempat Sampah)
routerAdd(
  "GET",
  "/api/admin/trash",
  (e) => {
    const authRecord = e.auth;
    if (!authRecord) {
      return e.json(401, { message: "Harus masuk terlebih dahulu." });
    }
    if (String(authRecord.getString("role") || "").toLowerCase() !== "admin") {
      return e.json(403, { message: "Akses ditolak. Khusus akun dengan peran Admin." });
    }

    const trashed = $app.findRecordsByFilter(
      "gate_transactions",
      "deleted_at != ''",
      "-deleted_at",
      200,
      0
    );

    const allItems = $app.findAllRecords("container_items");
    const itemsByTx = {};
    for (let i = 0; i < allItems.length; i++) {
      const it = allItems[i];
      const txId = it.getString("transaction");
      if (!txId) continue;
      if (!itemsByTx[txId]) itemsByTx[txId] = [];
      itemsByTx[txId].push({
        id: it.id,
        sequenceOrder: it.getInt("sequence_order") || 1,
        containerNumber: String(it.getString("container_number") || "").toUpperCase().replace(/\s+/g, ""),
        isoCode: String(it.getString("iso_code") || "").toUpperCase().replace(/\s+/g, ""),
        sizeFeet: it.getString("size_feet") || "",
        loadStatus: it.getString("load_status") || "",
        containerType: it.getString("container_type") || "DRY",
      });
    }

    const nowMs = Date.now();
    const retentionMs = 30 * 24 * 3600 * 1000;
    const result = [];
    for (let i = 0; i < trashed.length; i++) {
      const rec = trashed[i];
      const deletedAt = rec.getString("deleted_at") || "";
      const delMs = Date.parse(deletedAt);
      const remainingDays = Number.isFinite(delMs)
        ? Math.max(0, Math.ceil((delMs + retentionMs - nowMs) / (24 * 3600 * 1000)))
        : 30;
      const items = (itemsByTx[rec.id] || []).slice().sort((a, b) => a.sequenceOrder - b.sequenceOrder);

      result.push({
        id: rec.id,
        licensePlate: String(rec.getString("license_plate") || "").toUpperCase().replace(/\s+/g, ""),
        direction: rec.getString("direction") || "IN",
        shiftDate: rec.getString("shift_date") || "",
        shiftType: rec.getString("shift_type") || "PAGI",
        displayTime: rec.getString("display_time") || "",
        officerName: rec.getString("officer_name") || "-",
        deletedAt: deletedAt,
        deletedBy: rec.getString("deleted_by") || "-",
        remainingDays: remainingDays,
        containers: items,
      });
    }

    return e.json(200, { items: result, retentionDays: 30 });
  },
  $apis.requireAuth("users")
);

// 3. Admin: restore a trashed transaction back to active Web & Android boards
routerAdd(
  "POST",
  "/api/admin/trash/{id}/restore",
  (e) => {
    const authRecord = e.auth;
    if (!authRecord) {
      return e.json(401, { message: "Harus masuk terlebih dahulu." });
    }
    if (String(authRecord.getString("role") || "").toLowerCase() !== "admin") {
      return e.json(403, { message: "Akses ditolak. Khusus akun dengan peran Admin." });
    }

    const txId = String(e.request.pathValue("id") || "").trim();
    let rec;
    try {
      rec = $app.findRecordById("gate_transactions", txId);
    } catch (_) {
      return e.json(404, { message: "Transaksi tidak ditemukan." });
    }

    rec.set("deleted_at", "");
    rec.set("deleted_by", "");

    try {
      $app.save(rec);
    } catch (err) {
      return e.json(400, { message: "Gagal memulihkan transaksi: " + String(err) });
    }

    return e.json(200, {
      restored: true,
      id: rec.id,
      licensePlate: rec.getString("license_plate"),
    });
  },
  $apis.requireAuth("users")
);

// 4. Admin: permanently delete a trashed transaction (requires Admin password verification)
routerAdd(
  "POST",
  "/api/admin/trash/{id}/purge",
  (e) => {
    const authRecord = e.auth;
    if (!authRecord) {
      return e.json(401, { message: "Harus masuk terlebih dahulu." });
    }
    if (String(authRecord.getString("role") || "").toLowerCase() !== "admin") {
      return e.json(403, { message: "Akses ditolak. Khusus akun dengan peran Admin." });
    }

    const body = new DynamicModel({ adminPassword: "" });
    e.bindBody(body);
    const adminPassword = String(body.adminPassword || "");
    if (!adminPassword || !authRecord.validatePassword(adminPassword)) {
      return e.json(400, { message: "Kata sandi Admin Anda tidak cocok." });
    }

    const txId = String(e.request.pathValue("id") || "").trim();
    let rec;
    try {
      rec = $app.findRecordById("gate_transactions", txId);
    } catch (_) {
      return e.json(404, { message: "Transaksi tidak ditemukan." });
    }

    try {
      $app.delete(rec);
    } catch (err) {
      return e.json(400, { message: "Gagal menghapus permanen: " + String(err) });
    }

    return e.json(200, { purged: true, id: txId });
  },
  $apis.requireAuth("users")
);

// 5. Daily auto-purge of trashed items older than 30 days (runs at 20:30 UTC = 03:30 WIB)
cronAdd("purge_expired_trash", "30 20 * * *", () => {
  try {
    const cutoffIso = new Date(Date.now() - 30 * 24 * 3600 * 1000).toISOString();
    const expired = $app.findRecordsByFilter(
      "gate_transactions",
      "deleted_at != '' && deleted_at < {:cutoff}",
      "deleted_at",
      200,
      0,
      { cutoff: cutoffIso }
    );
    for (let i = 0; i < expired.length; i++) {
      try {
        $app.delete(expired[i]);
      } catch (_) {
        // Continue purging remaining items
      }
    }
  } catch (err) {
    $app.logger().error("purge_expired_trash cron error", "err", String(err));
  }
});
