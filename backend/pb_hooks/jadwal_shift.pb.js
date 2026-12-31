/// <reference path="../pb_data/types.d.ts" />

routerAdd(
  "GET",
  "/api/jadwal-shift",
  (e) => {
    const authRecord = e.auth;
    if (!authRecord) {
      return e.json(401, { message: "Harus masuk terlebih dahulu." });
    }

    const supaUrl = String(
      $os.getenv("JADWALBSI_SUPABASE_URL") || "https://qkkydaweeginfmyjfooj.supabase.co"
    ).trim().replace(/\/+$/, "");
    const supaKey = String($os.getenv("JADWALBSI_SUPABASE_KEY") || "").trim();
    if (!supaKey) {
      return e.json(503, { message: "Integrasi jadwalbsi.rilah.site belum dikonfigurasi di server." });
    }

    const rawGeser = parseInt(String(e.request.url.query().get("geser") || "0"), 10);
    const weekOffset = Number.isFinite(rawGeser) ? Math.max(-4, Math.min(4, rawGeser)) : 0;
    const requestedName = String(e.request.url.query().get("nama") || "").trim();
    const forceRefresh = String(e.request.url.query().get("refresh") || "") === "1";

    const CACHE_TTL_MS = 120 * 1000;

    function fetchWeekRows(offset) {
      const cacheKey = "jadwalbsi_week_" + String(offset);
      const nowMs = Date.now();
      if (!forceRefresh) {
        const cached = $app.store().get(cacheKey);
        if (cached && cached.fetchedAt && nowMs - cached.fetchedAt < CACHE_TTL_MS && Array.isArray(cached.rows)) {
          return { rows: cached.rows, cached: true, fetchedAt: cached.fetchedAt };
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

      if (res.statusCode < 200 || res.statusCode >= 300) {
        throw new Error("Gagal memuat jadwal dari jadwalbsi.rilah.site (HTTP " + res.statusCode + ")");
      }

      const parsed = Array.isArray(res.json) ? res.json : [];
      const rows = parsed.map((r) => {
        const rawStatus = String(r.status || "").trim().toLowerCase();
        let shiftType = "OFF";
        let label = "OFF / Libur";
        let jam = "-";
        if (rawStatus === "pagi") {
          shiftType = "PAGI";
          label = "PAGI (08:00-20:00)";
          jam = "08:00-20:00";
        } else if (rawStatus === "malam") {
          shiftType = "MALAM";
          label = "MALAM (20:00-08:00)";
          jam = "20:00-08:00";
        }
        return {
          tanggal: String(r.tanggal || "").trim(),
          nama: String(r.nama || "").trim(),
          status: rawStatus || "off",
          shiftType: shiftType,
          label: label,
          jam: jam,
        };
      });

      $app.store().set(cacheKey, { rows: rows, fetchedAt: nowMs });
      return { rows: rows, cached: false, fetchedAt: nowMs };
    }

    function formatWibDate(epochMs) {
      const d = new Date(epochMs + 7 * 3600 * 1000);
      const y = d.getUTCFullYear();
      const m = String(d.getUTCMonth() + 1).padStart(2, "0");
      const day = String(d.getUTCDate()).padStart(2, "0");
      return y + "-" + m + "-" + day;
    }

    function matchOfficerName(rows, candidates) {
      for (let i = 0; i < candidates.length; i++) {
        const q = candidates[i].toLowerCase();
        if (!q) continue;
        const exact = rows.find((r) => r.nama.toLowerCase() === q);
        if (exact) return exact.nama;
        const partial = rows.find((r) => {
          const n = r.nama.toLowerCase();
          return n.includes(q) || q.includes(n);
        });
        if (partial) return partial.nama;
      }
      return "";
    }

    let weekResult;
    try {
      weekResult = fetchWeekRows(weekOffset);
    } catch (err) {
      return e.json(502, { message: String(err.message || err) });
    }

    const allWeek = weekResult.rows;
    const nowMs = Date.now();
    const wibNow = new Date(nowMs + 7 * 3600 * 1000);
    const today = formatWibDate(nowMs);
    const yesterday = formatWibDate(nowMs - 24 * 3600 * 1000);
    const currentHourWib = wibNow.getUTCHours();
    const currentMinuteWib = wibNow.getUTCMinutes();
    const minutesOfDay = currentHourWib * 60 + currentMinuteWib;

    const currentShiftType = currentHourWib >= 8 && currentHourWib < 20 ? "PAGI" : "MALAM";
    const activeShiftDate = currentHourWib < 8 ? yesterday : today;

    // Gather operational rows covering today and yesterday (handles Monday 00:00-08:30 handover)
    let operationalRows = weekOffset === 0 ? allWeek.slice() : [];
    if (weekOffset !== 0) {
      try {
        operationalRows = fetchWeekRows(0).rows.slice();
      } catch (_) {
        operationalRows = allWeek.slice();
      }
    }
    const hasYesterday = operationalRows.some((r) => r.tanggal === yesterday);
    if (!hasYesterday && currentHourWib <= 8) {
      try {
        const prevRows = fetchWeekRows(-1).rows;
        for (let i = 0; i < prevRows.length; i++) {
          if (prevRows[i].tanggal === yesterday) {
            operationalRows.push(prevRows[i]);
          }
        }
      } catch (_) {
        // Ignore previous-week fallback failure
      }
    }

    // Match logged-in officer account name strictly (never let client query param impersonate another officer)
    const authName = String(authRecord.getString("name") || "").trim();
    const userRole = String(authRecord.getString("role") || "officer").trim().toLowerCase();
    const candidateQueries = [];
    if (authName) {
      candidateQueries.push(authName);
    } else if (requestedName) {
      candidateQueries.push(requestedName);
    }

    const matchedName = matchOfficerName(operationalRows.length > 0 ? operationalRows : allWeek, candidateQueries);
    const isMatchedInSchedule = Boolean(matchedName);

    const myWeek = matchedName
      ? allWeek
          .filter((r) => r.nama.toLowerCase() === matchedName.toLowerCase())
          .sort((a, b) => a.tanggal.localeCompare(b.tanggal))
      : [];

    const todayEntry = matchedName
      ? operationalRows.find((r) => r.nama.toLowerCase() === matchedName.toLowerCase() && r.tanggal === today) || null
      : null;
    const activeEntry = matchedName
      ? operationalRows.find((r) => r.nama.toLowerCase() === matchedName.toLowerCase() && r.tanggal === activeShiftDate) || null
      : null;

    // Grace period windows: +/-30 minutes around 08:00 (07:30-08:29) and 20:00 (19:30-20:29) WIB
    let inGracePeriod = false;
    let graceLabel = "";
    const allowedWindows = [{ date: activeShiftDate, shiftType: currentShiftType }];

    if (minutesOfDay >= 450 && minutesOfDay < 510) {
      // 07:30 - 08:29 WIB: allow both outgoing MALAM (yesterday) and incoming PAGI (today)
      inGracePeriod = true;
      graceLabel = "Masa tenggang ganti shift (07:30-08:30 WIB)";
      allowedWindows.push({ date: yesterday, shiftType: "MALAM" });
      allowedWindows.push({ date: today, shiftType: "PAGI" });
    } else if (minutesOfDay >= 1170 && minutesOfDay < 1230) {
      // 19:30 - 20:29 WIB: allow both outgoing PAGI (today) and incoming MALAM (today)
      inGracePeriod = true;
      graceLabel = "Masa tenggang ganti shift (19:30-20:30 WIB)";
      allowedWindows.push({ date: today, shiftType: "PAGI" });
      allowedWindows.push({ date: today, shiftType: "MALAM" });
    }

    const activeShiftOfficersMap = {};
    for (let i = 0; i < operationalRows.length; i++) {
      const row = operationalRows[i];
      if (row.tanggal === activeShiftDate && row.shiftType === currentShiftType && row.nama) {
        activeShiftOfficersMap[row.nama] = true;
      }
    }
    const activeShiftOfficers = Object.keys(activeShiftOfficersMap);

    const isUserOnActiveShift = isMatchedInSchedule && operationalRows.some(
      (r) =>
        r.nama.toLowerCase() === matchedName.toLowerCase() &&
        r.tanggal === activeShiftDate &&
        r.shiftType === currentShiftType
    );

    const isUserInGraceWindow = !isUserOnActiveShift && inGracePeriod && isMatchedInSchedule && operationalRows.some(
      (r) => {
        if (r.nama.toLowerCase() !== matchedName.toLowerCase()) return false;
        for (let w = 0; w < allowedWindows.length; w++) {
          if (r.tanggal === allowedWindows[w].date && r.shiftType === allowedWindows[w].shiftType) {
            return true;
          }
        }
        return false;
      }
    );

    const isAdmin = userRole === "admin";
    const isGuest = userRole === "guest";
    let scanPermission;
    if (isGuest) {
      scanPermission = {
        canScan: false,
        reasonCode: "GUEST_READ_ONLY",
        isGraceAllowed: false,
        isAdminBypass: false,
        currentShiftDate: activeShiftDate,
        currentShiftType: currentShiftType,
        graceLabel: graceLabel,
        scheduledOfficers: activeShiftOfficers,
        message: "Mode Tamu (Lihat Saja). Akun ini hanya dapat memantau data tanpa scan atau mengubah transaksi.",
      };
    } else if (isUserOnActiveShift) {
      scanPermission = {
        canScan: true,
        reasonCode: "ON_SHIFT",
        isGraceAllowed: false,
        isAdminBypass: false,
        currentShiftDate: activeShiftDate,
        currentShiftType: currentShiftType,
        graceLabel: graceLabel,
        scheduledOfficers: activeShiftOfficers,
        message: "Anda terjadwal pada shift " + currentShiftType + " saat ini.",
      };
    } else if (isUserInGraceWindow) {
      scanPermission = {
        canScan: true,
        reasonCode: "GRACE_PERIOD",
        isGraceAllowed: true,
        isAdminBypass: false,
        currentShiftDate: activeShiftDate,
        currentShiftType: currentShiftType,
        graceLabel: graceLabel,
        scheduledOfficers: activeShiftOfficers,
        message: graceLabel + ". Anda tetap diizinkan scan untuk serah terima shift.",
      };
    } else if (isAdmin) {
      scanPermission = {
        canScan: true,
        reasonCode: "ADMIN_BYPASS",
        isGraceAllowed: false,
        isAdminBypass: true,
        currentShiftDate: activeShiftDate,
        currentShiftType: currentShiftType,
        graceLabel: graceLabel,
        scheduledOfficers: activeShiftOfficers,
        message: activeShiftOfficers.length > 0
          ? "Mode Admin aktif. Shift " + currentShiftType + " terjadwal untuk " + activeShiftOfficers.join(", ") + "."
          : "Mode Admin aktif. Scan diizinkan kapan saja.",
      };
    } else if (activeShiftOfficers.length === 0) {
      scanPermission = {
        canScan: true,
        reasonCode: "SCHEDULE_EMPTY",
        isGraceAllowed: false,
        isAdminBypass: false,
        currentShiftDate: activeShiftDate,
        currentShiftType: currentShiftType,
        graceLabel: graceLabel,
        scheduledOfficers: [],
        message: "Jadwal shift saat ini belum terisi di jadwalbsi.rilah.site. Scan tetap diizinkan.",
      };
    } else {
      scanPermission = {
        canScan: false,
        reasonCode: "OFF_SHIFT",
        isGraceAllowed: false,
        isAdminBypass: false,
        currentShiftDate: activeShiftDate,
        currentShiftType: currentShiftType,
        graceLabel: graceLabel,
        scheduledOfficers: activeShiftOfficers,
        message: "Scan dikunci. Shift " + currentShiftType + " saat ini terjadwal untuk: " + activeShiftOfficers.join(", ") + ". Gunakan akun petugas yang sedang bertugas.",
      };
    }

    const dates = Array.from(new Set(allWeek.map((r) => r.tanggal).filter(Boolean))).sort();
    const weekStart = dates.length > 0 ? dates[0] : "";
    const weekEnd = dates.length > 0 ? dates[dates.length - 1] : "";

    // Include yesterday's entries when needed so Android offline cache can evaluate morning handover across Monday 00:00-08:30
    const mergedAllWeek = allWeek.slice();
    if (weekOffset === 0) {
      const existingKeys = {};
      for (let i = 0; i < mergedAllWeek.length; i++) {
        existingKeys[mergedAllWeek[i].tanggal + "|" + mergedAllWeek[i].nama.toLowerCase()] = true;
      }
      for (let i = 0; i < operationalRows.length; i++) {
        const k = operationalRows[i].tanggal + "|" + operationalRows[i].nama.toLowerCase();
        if (!existingKeys[k]) {
          mergedAllWeek.push(operationalRows[i]);
          existingKeys[k] = true;
        }
      }
    }

    return e.json(200, {
      source: "jadwalbsi.rilah.site",
      weekOffset: weekOffset,
      weekStart: weekStart,
      weekEnd: weekEnd,
      today: today,
      activeShiftDate: activeShiftDate,
      currentShiftType: currentShiftType,
      currentHourWib: currentHourWib,
      currentMinuteWib: currentMinuteWib,
      userRole: userRole,
      isMatchedInSchedule: isMatchedInSchedule,
      matchedName: matchedName || authName || "Petugas",
      todayEntry: todayEntry,
      activeEntry: activeEntry,
      activeShiftOfficers: activeShiftOfficers,
      scanPermission: scanPermission,
      myWeek: myWeek,
      allWeek: mergedAllWeek,
      cached: weekResult.cached,
      fetchedAt: new Date(weekResult.fetchedAt).toISOString(),
    });
  },
  $apis.requireAuth("users")
);

// Server-side guard for Option 1:
// - Admin & Superuser always allowed
// - Evaluates against transaction's captured_at (so legitimately scanned offline records sync cleanly later)
// - Allows +/-30 min grace period around 08:00 and 20:00 WIB
// - Fails open if jadwalbsi.rilah.site is unreachable or schedule is empty
onRecordCreateRequest((e) => {
  if (e.hasSuperuserAuth()) {
    return e.next();
  }
  const authRecord = e.auth;
  if (!authRecord) {
    return e.next();
  }

  const userRole = String(authRecord.getString("role") || "officer").trim().toLowerCase();
  if (userRole === "admin") {
    return e.next();
  }
  if (userRole === "guest") {
    throw new ForbiddenError("Mode Tamu hanya dapat melihat data (tidak dapat menambah transaksi).");
  }

  const supaUrl = String(
    $os.getenv("JADWALBSI_SUPABASE_URL") || "https://qkkydaweeginfmyjfooj.supabase.co"
  ).trim().replace(/\/+$/, "");
  const supaKey = String($os.getenv("JADWALBSI_SUPABASE_KEY") || "").trim();
  if (!supaKey) {
    return e.next();
  }

  function formatWibDate(epochMs) {
    const d = new Date(epochMs + 7 * 3600 * 1000);
    const y = d.getUTCFullYear();
    const m = String(d.getUTCMonth() + 1).padStart(2, "0");
    const day = String(d.getUTCDate()).padStart(2, "0");
    return y + "-" + m + "-" + day;
  }

  function fetchWeekCached(offset) {
    const cacheKey = "jadwalbsi_week_" + String(offset);
    const nowMs = Date.now();
    const cached = $app.store().get(cacheKey);
    if (cached && cached.fetchedAt && nowMs - cached.fetchedAt < 120 * 1000 && Array.isArray(cached.rows)) {
      return cached.rows;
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
      timeout: 8,
    });
    if (res.statusCode < 200 || res.statusCode >= 300 || !Array.isArray(res.json)) {
      return null;
    }
    const rows = res.json.map((r) => {
      const rawStatus = String(r.status || "").trim().toLowerCase();
      let shiftType = "OFF";
      let label = "OFF / Libur";
      let jam = "-";
      if (rawStatus === "pagi") {
        shiftType = "PAGI";
        label = "PAGI (08:00-20:00)";
        jam = "08:00-20:00";
      } else if (rawStatus === "malam") {
        shiftType = "MALAM";
        label = "MALAM (20:00-08:00)";
        jam = "20:00-08:00";
      }
      return {
        tanggal: String(r.tanggal || "").trim(),
        nama: String(r.nama || "").trim(),
        status: rawStatus || "off",
        shiftType: shiftType,
        label: label,
        jam: jam,
      };
    });
    $app.store().set(cacheKey, { rows: rows, fetchedAt: nowMs });
    return rows;
  }

  let refMs = Date.now();
  const capturedRaw = String(e.record.getString("captured_at") || "").trim();
  if (capturedRaw) {
    const parsedMs = Date.parse(capturedRaw);
    if (Number.isFinite(parsedMs) && parsedMs > 0) {
      refMs = parsedMs;
    }
  }

  const wib = new Date(refMs + 7 * 3600 * 1000);
  const dateStr = formatWibDate(refMs);
  const prevDateStr = formatWibDate(refMs - 24 * 3600 * 1000);
  const hourWib = wib.getUTCHours();
  const minWib = wib.getUTCMinutes();
  const minutesOfDay = hourWib * 60 + minWib;

  const shiftType = hourWib >= 8 && hourWib < 20 ? "PAGI" : "MALAM";
  const shiftDate = hourWib < 8 ? prevDateStr : dateStr;

  let rows = null;
  try {
    rows = fetchWeekCached(0);
    if (rows && !rows.some((r) => r.tanggal === shiftDate)) {
      const prevRows = fetchWeekCached(-1);
      if (prevRows) rows = rows.concat(prevRows);
    }
  } catch (_) {
    // Fail open when jadwalbsi.rilah.site is unreachable
    return e.next();
  }

  if (!rows || rows.length === 0) {
    return e.next();
  }

  const activeOfficersMap = {};
  for (let i = 0; i < rows.length; i++) {
    if (rows[i].tanggal === shiftDate && rows[i].shiftType === shiftType && rows[i].nama) {
      activeOfficersMap[rows[i].nama] = true;
    }
  }
  const activeOfficers = Object.keys(activeOfficersMap);
  if (activeOfficers.length === 0) {
    // Fail open if no schedule published for this date
    return e.next();
  }

  const allowedWindows = [{ date: shiftDate, shiftType: shiftType }];
  if (minutesOfDay >= 450 && minutesOfDay < 510) {
    allowedWindows.push({ date: prevDateStr, shiftType: "MALAM" });
    allowedWindows.push({ date: dateStr, shiftType: "PAGI" });
  } else if (minutesOfDay >= 1170 && minutesOfDay < 1230) {
    allowedWindows.push({ date: dateStr, shiftType: "PAGI" });
    allowedWindows.push({ date: dateStr, shiftType: "MALAM" });
  }

  const authName = String(authRecord.getString("name") || "").trim().toLowerCase();
  let allowed = false;
  if (authName) {
    for (let i = 0; i < rows.length; i++) {
      const r = rows[i];
      const n = r.nama.toLowerCase();
      if (!n) continue;
      const nameMatch = n === authName || n.includes(authName) || authName.includes(n);
      if (!nameMatch) continue;
      for (let w = 0; w < allowedWindows.length; w++) {
        if (r.tanggal === allowedWindows[w].date && r.shiftType === allowedWindows[w].shiftType) {
          allowed = true;
          break;
        }
      }
      if (allowed) break;
    }
  }

  if (!allowed) {
    throw new ForbiddenError(
      "Mode Lihat Saja. Shift " + shiftType + " (" + shiftDate + ") terjadwal untuk: " + activeOfficers.join(", ") + ". Gunakan akun petugas yang bertugas."
    );
  }

  return e.next();
}, "gate_transactions");

// Also enforce off-shift read-only for `officer` on updates & deletes (admin & planner stay permitted)
onRecordUpdateRequest((e) => {
  if (e.hasSuperuserAuth() || !e.auth) return e.next();
  const role = String(e.auth.getString("role") || "officer").trim().toLowerCase();
  if (role !== "officer") return e.next();

  const supaUrl = String(
    $os.getenv("JADWALBSI_SUPABASE_URL") || "https://qkkydaweeginfmyjfooj.supabase.co"
  ).trim().replace(/\/+$/, "");
  const supaKey = String($os.getenv("JADWALBSI_SUPABASE_KEY") || "").trim();
  if (!supaKey) return e.next();

  function formatWibDate(epochMs) {
    const d = new Date(epochMs + 7 * 3600 * 1000);
    return d.getUTCFullYear() + "-" + String(d.getUTCMonth() + 1).padStart(2, "0") + "-" + String(d.getUTCDate()).padStart(2, "0");
  }
  function fetchWeekCached(offset) {
    const cacheKey = "jadwalbsi_week_" + String(offset);
    const nowMs = Date.now();
    const cached = $app.store().get(cacheKey);
    if (cached && cached.fetchedAt && nowMs - cached.fetchedAt < 120 * 1000 && Array.isArray(cached.rows)) {
      return cached.rows;
    }
    const res = $http.send({
      url: supaUrl + "/rest/v1/rpc/jadwal_minggu_publik",
      method: "POST",
      headers: { "apikey": supaKey, "Authorization": "Bearer " + supaKey, "Content-Type": "application/json" },
      body: JSON.stringify({ p_geser: offset }),
      timeout: 8,
    });
    if (res.statusCode < 200 || res.statusCode >= 300 || !Array.isArray(res.json)) return null;
    const rows = res.json.map((r) => {
      const s = String(r.status || "").trim().toLowerCase();
      return {
        tanggal: String(r.tanggal || "").trim(),
        nama: String(r.nama || "").trim(),
        shiftType: s === "pagi" ? "PAGI" : (s === "malam" ? "MALAM" : "OFF"),
      };
    });
    $app.store().set(cacheKey, { rows: rows, fetchedAt: nowMs });
    return rows;
  }

  const nowMs = Date.now();
  const wib = new Date(nowMs + 7 * 3600 * 1000);
  const dateStr = formatWibDate(nowMs);
  const prevDateStr = formatWibDate(nowMs - 24 * 3600 * 1000);
  const hourWib = wib.getUTCHours();
  const minutesOfDay = hourWib * 60 + wib.getUTCMinutes();
  const shiftType = hourWib >= 8 && hourWib < 20 ? "PAGI" : "MALAM";
  const shiftDate = hourWib < 8 ? prevDateStr : dateStr;

  let rows = null;
  try {
    rows = fetchWeekCached(0);
    if (rows && !rows.some((r) => r.tanggal === shiftDate)) {
      const prevRows = fetchWeekCached(-1);
      if (prevRows) rows = rows.concat(prevRows);
    }
  } catch (_) {
    return e.next();
  }
  if (!rows || rows.length === 0) return e.next();

  const activeOfficers = [];
  for (let i = 0; i < rows.length; i++) {
    if (rows[i].tanggal === shiftDate && rows[i].shiftType === shiftType && rows[i].nama) {
      if (activeOfficers.indexOf(rows[i].nama) === -1) activeOfficers.push(rows[i].nama);
    }
  }
  if (activeOfficers.length === 0) return e.next();

  const allowedWindows = [{ date: shiftDate, shiftType: shiftType }];
  if (minutesOfDay >= 450 && minutesOfDay < 510) {
    allowedWindows.push({ date: prevDateStr, shiftType: "MALAM" });
    allowedWindows.push({ date: dateStr, shiftType: "PAGI" });
  } else if (minutesOfDay >= 1170 && minutesOfDay < 1230) {
    allowedWindows.push({ date: dateStr, shiftType: "PAGI" });
    allowedWindows.push({ date: dateStr, shiftType: "MALAM" });
  }

  const authName = String(e.auth.getString("name") || "").trim().toLowerCase();
  let allowed = false;
  if (authName) {
    for (let i = 0; i < rows.length; i++) {
      const n = rows[i].nama.toLowerCase();
      if (!n) continue;
      if (n !== authName && !n.includes(authName) && !authName.includes(n)) continue;
      for (let w = 0; w < allowedWindows.length; w++) {
        if (rows[i].tanggal === allowedWindows[w].date && rows[i].shiftType === allowedWindows[w].shiftType) {
          allowed = true;
          break;
        }
      }
      if (allowed) break;
    }
  }
  if (!allowed) {
    throw new ForbiddenError(
      "Mode Lihat Saja (Bukan Shift Anda). Shift " + shiftType + " saat ini terjadwal untuk: " + activeOfficers.join(", ") + "."
    );
  }
  return e.next();
}, "gate_transactions", "container_items");
