/// <reference path="../pb_data/types.d.ts" />

migrate((app) => {
  try {
    const rec = app.findAuthRecordByEmail("users", "rizki@gate.rilah.site");
    if (rec && String(rec.getString("role") || "").toLowerCase() !== "admin") {
      rec.set("role", "admin");
      app.save(rec);
    }
  } catch (_) {
    // Ignore if account not present
  }
}, () => {});
