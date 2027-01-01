/// <reference path="../pb_data/types.d.ts" />

// 1. List all users (Admin only)
routerAdd(
  "GET",
  "/api/admin/users",
  (e) => {
    const authRecord = e.auth;
    if (!authRecord) {
      return e.json(401, { message: "Harus masuk terlebih dahulu." });
    }
    if (String(authRecord.getString("role") || "").toLowerCase() !== "admin") {
      return e.json(403, { message: "Akses ditolak. Khusus akun dengan peran Admin." });
    }

    const records = $app.findAllRecords("users");
    const items = [];
    for (let i = 0; i < records.length; i++) {
      const rec = records[i];
      items.push({
        id: rec.id,
        email: rec.email(),
        name: rec.getString("name"),
        role: rec.getString("role") || "officer",
        shiftGroup: String(rec.getString("shift_group") || "").trim().toLowerCase(),
        created: rec.getString("created"),
        updated: rec.getString("updated"),
      });
    }

    const roleRank = { admin: 0, planner: 1, officer: 2, guest: 3 };
    items.sort((a, b) => {
      const ra = roleRank[String(a.role).toLowerCase()];
      const rb = roleRank[String(b.role).toLowerCase()];
      const na = typeof ra === "number" ? ra : 9;
      const nb = typeof rb === "number" ? rb : 9;
      if (na !== nb) return na - nb;
      return String(a.name || a.email).localeCompare(String(b.name || b.email));
    });

    return e.json(200, { items: items, currentAdminId: authRecord.id });
  },
  $apis.requireAuth("users")
);

// 2. Create a new user account (Admin only + password re-verification)
routerAdd(
  "POST",
  "/api/admin/users",
  (e) => {
    const authRecord = e.auth;
    if (!authRecord) {
      return e.json(401, { message: "Harus masuk terlebih dahulu." });
    }
    if (String(authRecord.getString("role") || "").toLowerCase() !== "admin") {
      return e.json(403, { message: "Akses ditolak. Khusus akun dengan peran Admin." });
    }

    const body = new DynamicModel({
      adminPassword: "",
      name: "",
      email: "",
      password: "",
      role: "officer",
      shiftGroup: "",
    });
    e.bindBody(body);

    const adminPassword = String(body.adminPassword || "");
    const name = String(body.name || "").trim();
    const email = String(body.email || "").trim().toLowerCase();
    const password = String(body.password || "");
    const role = String(body.role || "officer").trim().toLowerCase();
    const shiftGroup = String(body.shiftGroup || "").trim().toLowerCase();
    const allowedRoles = ["officer", "planner", "admin", "guest"];
    const allowedGroups = ["", "grup_a", "grup_b", "grup_c"];

    if (!adminPassword || !authRecord.validatePassword(adminPassword)) {
      return e.json(400, { message: "Kata sandi Admin Anda tidak cocok." });
    }
    if (!name) {
      return e.json(400, { message: "Nama akun wajib diisi." });
    }
    if (!email || !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) {
      return e.json(400, { message: "Format email tidak valid." });
    }
    if (password.length < 8) {
      return e.json(400, { message: "Kata sandi akun baru minimal 8 karakter." });
    }
    if (allowedRoles.indexOf(role) === -1) {
      return e.json(400, { message: "Peran tidak valid. Pilih officer, planner, admin, atau guest." });
    }
    if (allowedGroups.indexOf(shiftGroup) === -1) {
      return e.json(400, { message: "Grup shift tidak valid. Pilih Otomatis, Grup A, Grup B, atau Grup C." });
    }

    try {
      const existing = $app.findAuthRecordByEmail("users", email);
      if (existing) {
        return e.json(400, { message: "Email tersebut sudah terdaftar." });
      }
    } catch (_) {
      // Available
    }

    const collection = $app.findCollectionByNameOrId("users");
    const record = new Record(collection);
    record.setEmail(email);
    record.setPassword(password);
    record.set("name", name);
    record.set("role", role);
    record.set("shift_group", role === "guest" ? "" : shiftGroup);
    record.setVerified(true);

    try {
      $app.save(record);
    } catch (err) {
      return e.json(400, { message: "Gagal membuat akun: " + String(err) });
    }

    return e.json(201, {
      record: {
        id: record.id,
        email: record.email(),
        name: record.getString("name"),
        role: record.getString("role") || "officer",
        shiftGroup: String(record.getString("shift_group") || "").trim().toLowerCase(),
        created: record.getString("created"),
        updated: record.getString("updated"),
      },
    });
  },
  $apis.requireAuth("users")
);

// 3. Update user account or reset password (Admin only + password re-verification)
routerAdd(
  "PATCH",
  "/api/admin/users/{id}",
  (e) => {
    const authRecord = e.auth;
    if (!authRecord) {
      return e.json(401, { message: "Harus masuk terlebih dahulu." });
    }
    if (String(authRecord.getString("role") || "").toLowerCase() !== "admin") {
      return e.json(403, { message: "Akses ditolak. Khusus akun dengan peran Admin." });
    }

    const targetId = String(e.request.pathValue("id") || "").trim();
    let target;
    try {
      target = $app.findRecordById("users", targetId);
    } catch (_) {
      return e.json(404, { message: "Akun tidak ditemukan." });
    }

    const body = new DynamicModel({
      adminPassword: "",
      name: "",
      email: "",
      role: "",
      shiftGroup: "__UNCHANGED__",
      newPassword: "",
    });
    e.bindBody(body);

    const adminPassword = String(body.adminPassword || "");
    const name = String(body.name || "").trim();
    const email = String(body.email || "").trim().toLowerCase();
    const role = String(body.role || "").trim().toLowerCase();
    const rawShiftGroup = String(body.shiftGroup === undefined || body.shiftGroup === null ? "__UNCHANGED__" : body.shiftGroup).trim().toLowerCase();
    const newPassword = String(body.newPassword || "");
    const allowedRoles = ["officer", "planner", "admin", "guest"];
    const allowedGroups = ["", "grup_a", "grup_b", "grup_c"];

    if (!adminPassword || !authRecord.validatePassword(adminPassword)) {
      return e.json(400, { message: "Kata sandi Admin Anda tidak cocok." });
    }

    if (email && email !== String(target.email()).toLowerCase()) {
      if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) {
        return e.json(400, { message: "Format email tidak valid." });
      }
      try {
        const existing = $app.findAuthRecordByEmail("users", email);
        if (existing && existing.id !== target.id) {
          return e.json(400, { message: "Email tersebut sudah digunakan akun lain." });
        }
      } catch (_) {
        // Available
      }
      target.setEmail(email);
    }

    if (name) {
      target.set("name", name);
    }

    if (role) {
      if (allowedRoles.indexOf(role) === -1) {
        return e.json(400, { message: "Peran tidak valid." });
      }
      const wasAdmin = String(target.getString("role") || "").toLowerCase() === "admin";
      if (wasAdmin && role !== "admin") {
        const allUsers = $app.findAllRecords("users");
        let adminCount = 0;
        for (let i = 0; i < allUsers.length; i++) {
          if (String(allUsers[i].getString("role") || "").toLowerCase() === "admin") {
            adminCount++;
          }
        }
        if (adminCount <= 1) {
          return e.json(400, { message: "Tidak bisa menurunkan peran Admin terakhir." });
        }
      }
      target.set("role", role);
    }

    if (rawShiftGroup !== "__unchanged__") {
      if (allowedGroups.indexOf(rawShiftGroup) === -1) {
        return e.json(400, { message: "Grup shift tidak valid. Pilih Otomatis, Grup A, Grup B, atau Grup C." });
      }
      const effectiveRole = role || String(target.getString("role") || "officer").toLowerCase();
      target.set("shift_group", effectiveRole === "guest" ? "" : rawShiftGroup);
    }

    if (newPassword) {
      if (newPassword.length < 8) {
        return e.json(400, { message: "Kata sandi baru minimal 8 karakter." });
      }
      target.setPassword(newPassword);
    }

    try {
      $app.save(target);
    } catch (err) {
      return e.json(400, { message: "Gagal memperbarui akun: " + String(err) });
    }

    const response = {
      record: {
        id: target.id,
        email: target.email(),
        name: target.getString("name"),
        role: target.getString("role") || "officer",
        shiftGroup: String(target.getString("shift_group") || "").trim().toLowerCase(),
        created: target.getString("created"),
        updated: target.getString("updated"),
      },
    };
    if (target.id === authRecord.id) {
      response.freshToken = target.newAuthToken();
    }
    return e.json(200, response);
  },
  $apis.requireAuth("users")
);

// 4. Delete user account (Admin only + password re-verification + anti-lockout)
routerAdd(
  "POST",
  "/api/admin/users/{id}/delete",
  (e) => {
    const authRecord = e.auth;
    if (!authRecord) {
      return e.json(401, { message: "Harus masuk terlebih dahulu." });
    }
    if (String(authRecord.getString("role") || "").toLowerCase() !== "admin") {
      return e.json(403, { message: "Akses ditolak. Khusus akun dengan peran Admin." });
    }

    const targetId = String(e.request.pathValue("id") || "").trim();
    if (targetId === authRecord.id) {
      return e.json(400, { message: "Tidak bisa menghapus akun Anda sendiri yang sedang aktif." });
    }

    let target;
    try {
      target = $app.findRecordById("users", targetId);
    } catch (_) {
      return e.json(404, { message: "Akun tidak ditemukan." });
    }

    const body = new DynamicModel({ adminPassword: "" });
    e.bindBody(body);

    const adminPassword = String(body.adminPassword || "");
    if (!adminPassword || !authRecord.validatePassword(adminPassword)) {
      return e.json(400, { message: "Kata sandi Admin Anda tidak cocok." });
    }

    const isTargetAdmin = String(target.getString("role") || "").toLowerCase() === "admin";
    if (isTargetAdmin) {
      const allUsers = $app.findAllRecords("users");
      let adminCount = 0;
      for (let i = 0; i < allUsers.length; i++) {
        if (String(allUsers[i].getString("role") || "").toLowerCase() === "admin") {
          adminCount++;
        }
      }
      if (adminCount <= 1) {
        return e.json(400, { message: "Tidak bisa menghapus satu-satunya akun Admin." });
      }
    }

    try {
      $app.delete(target);
    } catch (err) {
      return e.json(400, { message: "Gagal menghapus akun: " + String(err) });
    }

    return e.json(200, { deletedId: targetId });
  },
  $apis.requireAuth("users")
);

// 5. Cross-shift / Monthly recap & export data (Admin only)
routerAdd(
  "GET",
  "/api/admin/recap",
  (e) => {
    const authRecord = e.auth;
    if (!authRecord) {
      return e.json(401, { message: "Harus masuk terlebih dahulu." });
    }
    if (String(authRecord.getString("role") || "").toLowerCase() !== "admin") {
      return e.json(403, { message: "Akses ditolak. Khusus akun dengan peran Admin." });
    }

    function formatWibYmd(epochMs) {
      const d = new Date(epochMs + 7 * 3600 * 1000);
      const y = d.getUTCFullYear();
      const m = String(d.getUTCMonth() + 1).padStart(2, "0");
      const day = String(d.getUTCDate()).padStart(2, "0");
      return y + "-" + m + "-" + day;
    }

    function addDaysYmd(ymd, delta) {
      const p = String(ymd || "").split("-").map(Number);
      if (p.length !== 3) return ymd;
      const dt = new Date(Date.UTC(p[0], p[1] - 1, p[2] + delta));
      return (
        dt.getUTCFullYear() +
        "-" +
        String(dt.getUTCMonth() + 1).padStart(2, "0") +
        "-" +
        String(dt.getUTCDate()).padStart(2, "0")
      );
    }

    const todayWib = formatWibYmd(Date.now());
    const defaultFrom = todayWib.slice(0, 7) + "-01";
    const isAllMode = String(e.request.url.query().get("all") || "") === "1";
    const qFrom = String(e.request.url.query().get("from") || "").trim();
    const qTo = String(e.request.url.query().get("to") || "").trim();
    const ymdRe = /^\d{4}-\d{2}-\d{2}$/;
    const fromDate = isAllMode ? "" : (ymdRe.test(qFrom) ? qFrom : defaultFrom);
    const toDate = isAllMode ? "" : (ymdRe.test(qTo) ? qTo : todayWib);

    let txRecords;
    if (isAllMode) {
      txRecords = $app.findAllRecords("gate_transactions");
    } else {
      const fetchTo = addDaysYmd(toDate, 1);
      txRecords = $app.findAllRecords(
        "gate_transactions",
        $dbx.and(
          $dbx.exp("shift_date >= {:from}", { from: fromDate }),
          $dbx.exp("shift_date <= {:to}", { to: fetchTo })
        )
      );
    }

    const allItems = $app.findAllRecords("container_items");
    const itemsByTx = {};
    for (let i = 0; i < allItems.length; i++) {
      const it = allItems[i];
      const tid = it.getString("transaction");
      if (!itemsByTx[tid]) itemsByTx[tid] = [];
      itemsByTx[tid].push({
        sequenceOrder: it.getInt("sequence_order") || 1,
        containerNumber: String(it.getString("container_number") || "").toUpperCase().replace(/\s+/g, ""),
        isoCode: String(it.getString("iso_code") || "").toUpperCase(),
        sizeFeet: it.getString("size_feet") || "40'",
        containerType: it.getString("container_type") || "DRY",
        loadStatus: it.getString("load_status") || "FL",
        isIsoValid: Boolean(it.getBool("is_iso_valid")),
      });
    }

    const filteredTx = [];
    for (let i = 0; i < txRecords.length; i++) {
      const rec = txRecords[i];
      if (String(rec.getString("deleted_at") || "").trim()) continue;
      const actualDate = String(rec.getString("shift_date") || "").trim();
      const displayTime = String(rec.getString("display_time") || "").trim();
      const hour = parseInt(displayTime.split(":")[0], 10);
      const shiftType = rec.getString("shift_type") === "PAGI" ? "PAGI" : "MALAM";
      const isNextDay = shiftType === "MALAM" && Number.isFinite(hour) && hour >= 0 && hour < 8;
      const shiftStartDate = isNextDay ? addDaysYmd(actualDate, -1) : actualDate;

      if (!isAllMode && (shiftStartDate < fromDate || shiftStartDate > toDate)) continue;

      const items = (itemsByTx[rec.id] || []).slice().sort((a, b) => a.sequenceOrder - b.sequenceOrder);
      filteredTx.push({
        id: rec.id,
        shiftStartDate: shiftStartDate,
        actualDate: actualDate,
        isNextDay: isNextDay,
        shiftType: shiftType,
        shiftLabel: shiftType === "PAGI" ? "PAGI (08:00-20:00)" : "MALAM (20:00-08:00)",
        displayTime: displayTime,
        direction: rec.getString("direction") || "IN",
        licensePlate: String(rec.getString("license_plate") || "").toUpperCase().replace(/\s+/g, ""),
        officerName: rec.getString("officer_name") || "-",
        updatedBy: rec.getString("updated_by") || "",
        isSharedToWa: Boolean(rec.getBool("is_shared_to_wa")),
        isProcessed: Boolean(rec.getBool("is_processed_by_planner")),
        capturedAt: rec.getString("captured_at") || "",
        items: items,
      });
    }

    filteredTx.sort((a, b) => {
      const ka = a.actualDate + " " + a.displayTime;
      const kb = b.actualDate + " " + b.displayTime;
      return ka.localeCompare(kb);
    });

    const summary = {
      totalTrucks: filteredTx.length,
      totalBoxes: 0,
      inBoxes: 0,
      in20: 0,
      in40: 0,
      outBoxes: 0,
      out20: 0,
      out40: 0,
      total20: 0,
      total40: 0,
      fl: 0,
      mt: 0,
      waSent: 0,
      processed: 0,
    };

    const shiftMap = {};
    const rows = [];

    for (let i = 0; i < filteredTx.length; i++) {
      const tx = filteredTx[i];
      if (tx.isSharedToWa) summary.waSent++;
      if (tx.isProcessed) summary.processed++;

      const sKey = tx.shiftStartDate + "|" + tx.shiftType;
      if (!shiftMap[sKey]) {
        shiftMap[sKey] = {
          shiftStartDate: tx.shiftStartDate,
          shiftType: tx.shiftType,
          shiftLabel: tx.shiftLabel,
          trucks: 0,
          boxes: 0,
          in20: 0,
          in40: 0,
          out20: 0,
          out40: 0,
          fl: 0,
          mt: 0,
          officersSet: {},
        };
      }
      const bucket = shiftMap[sKey];
      bucket.trucks++;
      if (tx.officerName) bucket.officersSet[tx.officerName] = true;

      const items = tx.items;
      if (items.length === 0) {
        rows.push({
          containerNumber: "",
          loadStatus: "",
          sizeFeet: "",
          licensePlate: tx.licensePlate,
          direction: tx.direction,
          displayTime: tx.displayTime,
          actualDate: tx.actualDate,
          dayNote: tx.isNextDay ? "Ganti Hari (+1)" : "Hari Shift",
          shiftStartDate: tx.shiftStartDate,
          shiftLabel: tx.shiftLabel,
          containerType: "",
          isoCode: "",
          validIso: "",
          sequenceOrder: "",
          officerName: tx.officerName,
          updatedBy: tx.updatedBy,
          capturedAt: tx.capturedAt,
        });
      } else {
        for (let j = 0; j < items.length; j++) {
          const c = items[j];
          summary.totalBoxes++;
          bucket.boxes++;
          const is20 = c.sizeFeet === "20'";
          const is40 = c.sizeFeet === "40'";
          if (is20) summary.total20++;
          if (is40) summary.total40++;
          if (tx.direction === "IN") {
            summary.inBoxes++;
            if (is20) { summary.in20++; bucket.in20++; }
            if (is40) { summary.in40++; bucket.in40++; }
          } else {
            summary.outBoxes++;
            if (is20) { summary.out20++; bucket.out20++; }
            if (is40) { summary.out40++; bucket.out40++; }
          }
          if (c.loadStatus === "FL") { summary.fl++; bucket.fl++; }
          if (c.loadStatus === "MT") { summary.mt++; bucket.mt++; }

          rows.push({
            containerNumber: c.containerNumber,
            loadStatus: c.loadStatus,
            sizeFeet: c.sizeFeet,
            licensePlate: tx.licensePlate,
            direction: tx.direction,
            displayTime: tx.displayTime,
            actualDate: tx.actualDate,
            dayNote: tx.isNextDay ? "Ganti Hari (+1)" : "Hari Shift",
            shiftStartDate: tx.shiftStartDate,
            shiftLabel: tx.shiftLabel,
            containerType: c.containerType,
            isoCode: c.isoCode,
            validIso: c.isIsoValid ? "VALID" : "CEK_MANUAL",
            sequenceOrder: c.sequenceOrder,
            officerName: tx.officerName,
            updatedBy: tx.updatedBy,
            capturedAt: tx.capturedAt,
          });
        }
      }
    }

    const byShift = Object.keys(shiftMap)
      .sort()
      .reverse()
      .map((k) => {
        const b = shiftMap[k];
        return {
          shiftStartDate: b.shiftStartDate,
          shiftType: b.shiftType,
          shiftLabel: b.shiftLabel,
          trucks: b.trucks,
          boxes: b.boxes,
          in20: b.in20,
          in40: b.in40,
          out20: b.out20,
          out40: b.out40,
          fl: b.fl,
          mt: b.mt,
          officers: Object.keys(b.officersSet).join(", "),
        };
      });

    return e.json(200, {
      from: fromDate,
      to: toDate,
      summary: summary,
      byShift: byShift,
      rows: rows,
    });
  },
  $apis.requireAuth("users")
);

// 6. Shift Groups Overview synced with jadwalbsi.rilah.site (Admin only)
routerAdd(
  "GET",
  "/api/admin/shift-groups",
  (e) => {
    const authRecord = e.auth;
    if (!authRecord) {
      return e.json(401, { message: "Harus masuk terlebih dahulu." });
    }
    if (String(authRecord.getString("role") || "").toLowerCase() !== "admin") {
      return e.json(403, { message: "Akses ditolak. Khusus akun dengan peran Admin." });
    }

    const supaUrl = String(
      $os.getenv("JADWALBSI_SUPABASE_URL") || "https://qkkydaweeginfmyjfooj.supabase.co"
    ).trim().replace(/\/+$/, "");
    const supaKey = String($os.getenv("JADWALBSI_SUPABASE_KEY") || "").trim();
    const forceRefresh = String(e.request.url.query().get("refresh") || "") === "1";
    const CACHE_TTL_MS = 120 * 1000;

    function formatWibDate(epochMs) {
      const d = new Date(epochMs + 7 * 3600 * 1000);
      return (
        d.getUTCFullYear() +
        "-" +
        String(d.getUTCMonth() + 1).padStart(2, "0") +
        "-" +
        String(d.getUTCDate()).padStart(2, "0")
      );
    }

    function expectedCycleStatus(groupId, ymd) {
      const parts = String(ymd || "").split("-").map(Number);
      if (parts.length !== 3) return "off";
      const anchorMs = Date.UTC(2026, 11, 28); // 2026-12-28
      const targetMs = Date.UTC(parts[0], parts[1] - 1, parts[2]);
      const diffDays = Math.round((targetMs - anchorMs) / 86400000);
      const mod = ((diffDays % 6) + 6) % 6;
      const cycle = ["pagi", "pagi", "malam", "malam", "off", "off"];
      if (groupId === "grup_a") return cycle[(mod + 4) % 6];
      if (groupId === "grup_b") return cycle[mod];
      if (groupId === "grup_c") return cycle[(mod + 2) % 6];
      return "off";
    }

    function statusMeta(raw) {
      const s = String(raw || "").trim().toLowerCase();
      if (s === "pagi") return { status: "pagi", shiftType: "PAGI", label: "PAGI (08:00-20:00)", jam: "08:00-20:00" };
      if (s === "malam") return { status: "malam", shiftType: "MALAM", label: "MALAM (20:00-08:00)", jam: "20:00-08:00" };
      return { status: "off", shiftType: "OFF", label: "OFF / Libur", jam: "-" };
    }

    function fetchWeekRows(offset) {
      if (!supaKey) return { rows: [], fetchedAt: Date.now() };
      const cacheKey = "jadwalbsi_week_" + String(offset);
      const nowMs = Date.now();
      if (!forceRefresh) {
        const cached = $app.store().get(cacheKey);
        if (cached && cached.fetchedAt && nowMs - cached.fetchedAt < CACHE_TTL_MS && Array.isArray(cached.rows)) {
          return { rows: cached.rows, fetchedAt: cached.fetchedAt };
        }
      }
      const res = $http.send({
        url: supaUrl + "/rest/v1/rpc/jadwal_minggu_publik",
        method: "POST",
        headers: {
          "apikey": supaKey,
          "Authorization": "Bearer " + supaKey,
          "Content-Type": "application/json",
        },
        body: JSON.stringify({ p_geser: offset }),
        timeout: 15,
      });
      if (res.statusCode < 200 || res.statusCode >= 300 || !Array.isArray(res.json)) {
        return { rows: [], fetchedAt: nowMs };
      }
      const rows = res.json.map((r) => {
        const m = statusMeta(r.status);
        return {
          tanggal: String(r.tanggal || "").trim(),
          nama: String(r.nama || "").trim(),
          status: m.status,
          shiftType: m.shiftType,
          label: m.label,
          jam: m.jam,
        };
      });
      $app.store().set(cacheKey, { rows: rows, fetchedAt: nowMs });
      return { rows: rows, fetchedAt: nowMs };
    }

    const nowMs = Date.now();
    const wibNow = new Date(nowMs + 7 * 3600 * 1000);
    const today = formatWibDate(nowMs);
    const yesterday = formatWibDate(nowMs - 86400000);
    const currentHourWib = wibNow.getUTCHours();
    const currentShiftType = currentHourWib >= 8 && currentHourWib < 20 ? "PAGI" : "MALAM";
    const activeShiftDate = currentHourWib < 8 ? yesterday : today;

    let weekRows = [];
    let fetchedAt = nowMs;
    try {
      const w0 = fetchWeekRows(0);
      weekRows = w0.rows.slice();
      fetchedAt = w0.fetchedAt;
    } catch (_) {}

    let opRows = weekRows.slice();
    if (!opRows.some((r) => r.tanggal === yesterday) && currentHourWib <= 8) {
      try {
        const prev = fetchWeekRows(-1).rows;
        for (let i = 0; i < prev.length; i++) {
          if (prev[i].tanggal === yesterday) opRows.push(prev[i]);
        }
      } catch (_) {}
    }

    const datesSet = {};
    for (let i = 0; i < weekRows.length; i++) {
      if (weekRows[i].tanggal) datesSet[weekRows[i].tanggal] = true;
    }
    const weekDates = Object.keys(datesSet).sort();

    // Cluster jadwalbsi officers into grup_a, grup_b, grup_c by best match against canonical 6-day cycle
    const byOfficer = {};
    for (let i = 0; i < opRows.length; i++) {
      const r = opRows[i];
      if (!r.nama || !r.tanggal) continue;
      if (!byOfficer[r.nama]) byOfficer[r.nama] = {};
      byOfficer[r.nama][r.tanggal] = r.status;
    }

    const groupDefs = [
      { id: "grup_a", label: "Grup A", jadwalMembers: [], dateCounts: {} },
      { id: "grup_b", label: "Grup B", jadwalMembers: [], dateCounts: {} },
      { id: "grup_c", label: "Grup C", jadwalMembers: [], dateCounts: {} },
    ];
    const groupById = { grup_a: groupDefs[0], grup_b: groupDefs[1], grup_c: groupDefs[2] };
    const memberGroupMap = {};

    const officerNames = Object.keys(byOfficer).sort((a, b) => a.localeCompare(b));
    for (let i = 0; i < officerNames.length; i++) {
      const oName = officerNames[i];
      const map = byOfficer[oName];
      const oDates = Object.keys(map);
      let bestId = "grup_a";
      let bestScore = -1;
      const ids = ["grup_a", "grup_b", "grup_c"];
      for (let g = 0; g < ids.length; g++) {
        let score = 0;
        for (let d = 0; d < oDates.length; d++) {
          if (map[oDates[d]] === expectedCycleStatus(ids[g], oDates[d])) score++;
        }
        if (score > bestScore) {
          bestScore = score;
          bestId = ids[g];
        }
      }
      groupById[bestId].jadwalMembers.push(oName);
      memberGroupMap[oName.toLowerCase()] = bestId;
      for (let d = 0; d < oDates.length; d++) {
        const dt = oDates[d];
        const st = map[dt];
        if (!groupById[bestId].dateCounts[dt]) groupById[bestId].dateCounts[dt] = {};
        groupById[bestId].dateCounts[dt][st] = (groupById[bestId].dateCounts[dt][st] || 0) + 1;
      }
    }

    function resolveGroupDateStatus(groupObj, ymd) {
      const counts = groupObj.dateCounts[ymd];
      if (counts) {
        let topStatus = "";
        let topCount = -1;
        const keys = Object.keys(counts);
        for (let k = 0; k < keys.length; k++) {
          if (counts[keys[k]] > topCount) {
            topCount = counts[keys[k]];
            topStatus = keys[k];
          }
        }
        if (topStatus) return statusMeta(topStatus);
      }
      return statusMeta(expectedCycleStatus(groupObj.id, ymd));
    }

    // Match ContainerGate users to groups (explicit shift_group overrides auto name-match)
    const userRecords = $app.findAllRecords("users");
    const assignedByGroup = { grup_a: [], grup_b: [], grup_c: [] };
    const unassignedUsers = [];
    const allUsers = [];

    function findAutoGroupForName(uName) {
      const q = String(uName || "").trim().toLowerCase();
      if (!q) return "";
      if (memberGroupMap[q]) return memberGroupMap[q];
      const names = Object.keys(memberGroupMap);
      for (let i = 0; i < names.length; i++) {
        if (names[i].indexOf(q) !== -1 || q.indexOf(names[i]) !== -1) {
          return memberGroupMap[names[i]];
        }
      }
      return "";
    }

    for (let i = 0; i < userRecords.length; i++) {
      const rec = userRecords[i];
      const role = String(rec.getString("role") || "officer").trim().toLowerCase();
      const uName = String(rec.getString("name") || "").trim();
      const explicitGroup = String(rec.getString("shift_group") || "").trim().toLowerCase();
      const validExplicit = (explicitGroup === "grup_a" || explicitGroup === "grup_b" || explicitGroup === "grup_c") ? explicitGroup : "";
      const autoGroup = role === "guest" ? "" : findAutoGroupForName(uName);
      const effectiveGroup = role === "guest" ? "" : (validExplicit || autoGroup);

      const uItem = {
        id: rec.id,
        name: uName,
        email: rec.email(),
        role: role,
        shiftGroup: validExplicit,
        autoGroup: autoGroup,
        effectiveGroup: effectiveGroup,
        isExplicit: Boolean(validExplicit),
      };
      allUsers.push(uItem);

      if (effectiveGroup && assignedByGroup[effectiveGroup]) {
        assignedByGroup[effectiveGroup].push(uItem);
      } else {
        unassignedUsers.push(uItem);
      }
    }

    const roleRank = { admin: 0, planner: 1, officer: 2, guest: 3 };
    function sortUsers(arr) {
      arr.sort((a, b) => {
        const ra = typeof roleRank[a.role] === "number" ? roleRank[a.role] : 9;
        const rb = typeof roleRank[b.role] === "number" ? roleRank[b.role] : 9;
        if (ra !== rb) return ra - rb;
        return String(a.name || a.email).localeCompare(String(b.name || b.email));
      });
    }
    sortUsers(allUsers);
    sortUsers(unassignedUsers);

    const groupsPayload = groupDefs.map((g) => {
      sortUsers(assignedByGroup[g.id]);
      const activeMeta = resolveGroupDateStatus(g, activeShiftDate);
      const todayMeta = resolveGroupDateStatus(g, today);
      const schedule = weekDates.map((dt) => {
        const m = resolveGroupDateStatus(g, dt);
        return {
          tanggal: dt,
          status: m.status,
          shiftType: m.shiftType,
          label: m.label,
        };
      });
      return {
        id: g.id,
        label: g.label,
        isOnDutyNow: activeMeta.shiftType === currentShiftType,
        activeShiftType: activeMeta.shiftType,
        activeLabel: activeMeta.label,
        todayShiftType: todayMeta.shiftType,
        todayLabel: todayMeta.label,
        jadwalMembers: g.jadwalMembers,
        assignedUsers: assignedByGroup[g.id],
        weekSchedule: schedule,
      };
    });

    return e.json(200, {
      source: "jadwalbsi.rilah.site",
      today: today,
      activeShiftDate: activeShiftDate,
      currentShiftType: currentShiftType,
      weekStart: weekDates.length > 0 ? weekDates[0] : "",
      weekEnd: weekDates.length > 0 ? weekDates[weekDates.length - 1] : "",
      groups: groupsPayload,
      unassignedUsers: unassignedUsers,
      allUsers: allUsers,
      fetchedAt: new Date(fetchedAt).toISOString(),
    });
  },
  $apis.requireAuth("users")
);

// 7. Quick-assign a user to a shift group (Admin only)
routerAdd(
  "POST",
  "/api/admin/shift-groups/assign",
  (e) => {
    const authRecord = e.auth;
    if (!authRecord) {
      return e.json(401, { message: "Harus masuk terlebih dahulu." });
    }
    if (String(authRecord.getString("role") || "").toLowerCase() !== "admin") {
      return e.json(403, { message: "Akses ditolak. Khusus akun dengan peran Admin." });
    }

    const body = new DynamicModel({
      userId: "",
      shiftGroup: "",
    });
    e.bindBody(body);

    const userId = String(body.userId || "").trim();
    const shiftGroup = String(body.shiftGroup || "").trim().toLowerCase();
    const allowedGroups = ["", "grup_a", "grup_b", "grup_c"];

    if (!userId) {
      return e.json(400, { message: "ID akun wajib diisi." });
    }
    if (allowedGroups.indexOf(shiftGroup) === -1) {
      return e.json(400, { message: "Grup shift tidak valid. Pilih Otomatis, Grup A, Grup B, atau Grup C." });
    }

    let target;
    try {
      target = $app.findRecordById("users", userId);
    } catch (_) {
      return e.json(404, { message: "Akun tidak ditemukan." });
    }

    const role = String(target.getString("role") || "officer").trim().toLowerCase();
    if (role === "guest" && shiftGroup !== "") {
      return e.json(400, { message: "Akun Tamu (Guest) selalu mode lihat saja dan tidak perlu grup shift." });
    }

    target.set("shift_group", shiftGroup);
    try {
      $app.save(target);
    } catch (err) {
      return e.json(400, { message: "Gagal menyimpan grup shift: " + String(err) });
    }

    return e.json(200, {
      record: {
        id: target.id,
        name: target.getString("name"),
        email: target.email(),
        role: role,
        shiftGroup: shiftGroup,
      },
    });
  },
  $apis.requireAuth("users")
);
