/// <reference path="../pb_data/types.d.ts" />

routerAdd(
  "POST",
  "/api/account/update-credentials",
  (e) => {
    const authRecord = e.auth;
    if (!authRecord) {
      return e.json(401, { message: "Harus masuk terlebih dahulu." });
    }

    const body = new DynamicModel({
      currentPassword: "",
      newEmail: "",
      newPassword: "",
      newName: "",
    });
    e.bindBody(body);

    const currentPassword = String(body.currentPassword || "");
    const newEmail = String(body.newEmail || "").trim().toLowerCase();
    const newPassword = String(body.newPassword || "");
    const newName = String(body.newName || "").trim();

    if (!currentPassword) {
      return e.json(400, { message: "Kata sandi saat ini wajib diisi." });
    }
    if (!authRecord.validatePassword(currentPassword)) {
      return e.json(400, { message: "Kata sandi saat ini tidak cocok." });
    }
    if (!newEmail && !newPassword && !newName) {
      return e.json(400, { message: "Isi email baru, kata sandi baru, atau nama baru." });
    }

    if (newEmail && newEmail !== String(authRecord.email()).toLowerCase()) {
      const emailOk = /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(newEmail);
      if (!emailOk) {
        return e.json(400, { message: "Format email baru tidak valid." });
      }
      try {
        const existing = $app.findAuthRecordByEmail("users", newEmail);
        if (existing && existing.id !== authRecord.id) {
          return e.json(400, { message: "Email tersebut sudah digunakan akun lain." });
        }
      } catch (_) {
        // Not found -> available
      }
      authRecord.setEmail(newEmail);
    }

    if (newPassword) {
      if (newPassword.length < 8) {
        return e.json(400, { message: "Kata sandi baru minimal 8 karakter." });
      }
      authRecord.setPassword(newPassword);
    }

    if (newName) {
      authRecord.set("name", newName);
    }

    try {
      $app.save(authRecord);
    } catch (err) {
      return e.json(400, { message: "Gagal menyimpan perubahan akun: " + String(err) });
    }

    const freshToken = authRecord.newAuthToken();
    return e.json(200, {
      token: freshToken,
      record: {
        id: authRecord.id,
        email: authRecord.email(),
        name: authRecord.getString("name"),
        role: authRecord.getString("role"),
      },
    });
  },
  $apis.requireAuth("users")
);
