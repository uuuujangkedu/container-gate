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
    const currentHourWib = wibNow.getUTCHours();
    const activeShiftDate = currentHourWib < 8
      ? formatWibDate(nowMs - 24 * 3600 * 1000)
      : today;

    // Match active officer name: explicit query > logged-in user name > default "Rizki"
    const authName = String(authRecord.getString("name") || "").trim();
    const candidateQueries = [];
    if (requestedName) candidateQueries.push(requestedName);
    if (authName && authName.toLowerCase() !== requestedName.toLowerCase()) candidateQueries.push(authName);
    if (!candidateQueries.some((q) => q.toLowerCase() === "rizki")) candidateQueries.push("Rizki");

    let matchedName = "";
    for (let i = 0; i < candidateQueries.length; i++) {
      const q = candidateQueries[i].toLowerCase();
      const exact = allWeek.find((r) => r.nama.toLowerCase() === q);
      if (exact) {
        matchedName = exact.nama;
        break;
      }
      const partial = allWeek.find((r) => r.nama.toLowerCase().includes(q) || q.includes(r.nama.toLowerCase()));
      if (partial) {
        matchedName = partial.nama;
        break;
      }
    }

    const myWeek = matchedName
      ? allWeek
          .filter((r) => r.nama.toLowerCase() === matchedName.toLowerCase())
          .sort((a, b) => a.tanggal.localeCompare(b.tanggal))
      : [];

    let todayEntry = myWeek.find((r) => r.tanggal === today) || null;
    let activeEntry = myWeek.find((r) => r.tanggal === activeShiftDate) || null;

    // If looking at current week (0) during 00:00-07:59 Monday, activeShiftDate is Sunday in week -1
    if (weekOffset === 0 && matchedName && !activeEntry && activeShiftDate !== today) {
      try {
        const prev = fetchWeekRows(-1);
        activeEntry = prev.rows.find(
          (r) => r.nama.toLowerCase() === matchedName.toLowerCase() && r.tanggal === activeShiftDate
        ) || null;
      } catch (_) {
        // Ignore fallback failure
      }
    }

    // If viewing another week offset (e.g. +1 or -1), still include real today's & active shift status from week 0
    if (weekOffset !== 0 && matchedName) {
      try {
        const cur = fetchWeekRows(0);
        const curMyWeek = cur.rows.filter((r) => r.nama.toLowerCase() === matchedName.toLowerCase());
        todayEntry = curMyWeek.find((r) => r.tanggal === today) || todayEntry;
        activeEntry = curMyWeek.find((r) => r.tanggal === activeShiftDate) || activeEntry;
      } catch (_) {
        // Ignore
      }
    }

    const dates = Array.from(new Set(allWeek.map((r) => r.tanggal).filter(Boolean))).sort();
    const weekStart = dates.length > 0 ? dates[0] : "";
    const weekEnd = dates.length > 0 ? dates[dates.length - 1] : "";

    return e.json(200, {
      source: "jadwalbsi.rilah.site",
      weekOffset: weekOffset,
      weekStart: weekStart,
      weekEnd: weekEnd,
      today: today,
      activeShiftDate: activeShiftDate,
      currentHourWib: currentHourWib,
      matchedName: matchedName || "Rizki",
      todayEntry: todayEntry,
      activeEntry: activeEntry,
      myWeek: myWeek,
      allWeek: allWeek,
      cached: weekResult.cached,
      fetchedAt: new Date(weekResult.fetchedAt).toISOString(),
    });
  },
  $apis.requireAuth("users")
);
