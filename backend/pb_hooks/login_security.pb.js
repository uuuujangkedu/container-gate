/// <reference path="../pb_data/types.d.ts" />

// Record every password login into `login_events` (broadcasts real-time SSE alert to active devices)
// and rotate `active_android_session` on Android logins (for officer/planner single-session enforcement).
onRecordAuthRequest((e) => {
  if (e.authMethod !== "password" || !e.record) {
    return e.next();
  }

  try {
    const reqInfo = e.requestInfo();
    const hdrs = (reqInfo && reqInfo.headers) ? reqInfo.headers : {};
    function getHdr(key) {
      const k1 = key.toLowerCase();
      const k2 = k1.replace(/-/g, "_");
      if (hdrs[k2]) return String(hdrs[k2]).trim();
      if (hdrs[k1]) return String(hdrs[k1]).trim();
      return "";
    }

    const ua = getHdr("user-agent");
    const clientHeader = getHdr("x-client-type").toLowerCase();
    const deviceHeader = getHdr("x-device-label");

    const isAndroid =
      clientHeader === "android" ||
      ua.indexOf("ContainerGateOCR-Android") !== -1 ||
      ua.indexOf("okhttp") !== -1;
    const clientType = isAndroid ? "android" : "web";

    let deviceLabel = deviceHeader;
    if (!deviceLabel) {
      if (isAndroid) {
        deviceLabel = "Aplikasi Android";
      } else {
        let browser = "Browser";
        if (ua.indexOf("Edg/") !== -1) browser = "Edge";
        else if (ua.indexOf("OPR/") !== -1 || ua.indexOf("Opera") !== -1) browser = "Opera";
        else if (ua.indexOf("Firefox/") !== -1) browser = "Firefox";
        else if (ua.indexOf("Chrome/") !== -1) browser = "Chrome";
        else if (ua.indexOf("Safari/") !== -1) browser = "Safari";

        let os = "Web";
        if (ua.indexOf("Android") !== -1) os = "Android";
        else if (ua.indexOf("iPhone") !== -1 || ua.indexOf("iPad") !== -1) os = "iOS";
        else if (ua.indexOf("Windows") !== -1) os = "Windows";
        else if (ua.indexOf("Mac OS X") !== -1) os = "macOS";
        else if (ua.indexOf("Linux") !== -1) os = "Linux";

        deviceLabel = browser + " (" + os + ")";
      }
    }

    let ip = "";
    try {
      ip = String(e.realIP() || "").trim();
    } catch (_) {
      ip = getHdr("x-forwarded-for").split(",")[0].trim();
    }
    if (!ip || ip === "172.18.0.1" || ip === "127.0.0.1") {
      const fwd = getHdr("x-forwarded-for").split(",")[0].trim();
      if (fwd) ip = fwd;
    }

    const sessionId = $security.randomString(24);
    if (isAndroid) {
      e.record.set("active_android_session", sessionId);
      $app.save(e.record);
    }

    const logCol = $app.findCollectionByNameOrId("login_events");
    const logRec = new Record(logCol);
    logRec.set("user", e.record.id);
    logRec.set("user_name", String(e.record.getString("name") || "").trim() || e.record.email());
    logRec.set("user_email", e.record.email());
    logRec.set("user_role", String(e.record.getString("role") || "officer").trim().toLowerCase());
    logRec.set("client_type", clientType);
    logRec.set("device_label", deviceLabel.slice(0, 80));
    logRec.set("ip_address", ip.slice(0, 64));
    logRec.set("session_id", sessionId);
    $app.save(logRec);
  } catch (err) {
    // Never block login if audit logging fails
    $app.logger().error("login_security hook error", "err", String(err));
  }

  return e.next();
}, "users");

// Admin endpoint: list recent login events across all accounts
routerAdd(
  "GET",
  "/api/admin/login-logs",
  (e) => {
    const authRecord = e.auth;
    if (!authRecord) {
      return e.json(401, { message: "Harus masuk terlebih dahulu." });
    }
    if (String(authRecord.getString("role") || "").toLowerCase() !== "admin") {
      return e.json(403, { message: "Akses ditolak. Khusus akun dengan peran Admin." });
    }

    const records = $app.findRecordsByFilter(
      "login_events",
      "id != ''",
      "-created",
      60,
      0
    );

    const items = [];
    for (let i = 0; i < records.length; i++) {
      const r = records[i];
      items.push({
        id: r.id,
        userId: r.getString("user"),
        userName: r.getString("user_name") || "-",
        userEmail: r.getString("user_email") || "-",
        userRole: r.getString("user_role") || "officer",
        clientType: r.getString("client_type") || "web",
        deviceLabel: r.getString("device_label") || "-",
        ipAddress: r.getString("ip_address") || "-",
        sessionId: r.getString("session_id") || "",
        created: r.getString("created") || "",
      });
    }

    return e.json(200, { items: items });
  },
  $apis.requireAuth("users")
);
