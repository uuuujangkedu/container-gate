/// <reference path="../pb_data/types.d.ts" />

migrate((app) => {
  // 1. Add "guest" role option + extend auth token duration to 30 days (2592000s)
  const users = app.findCollectionByNameOrId("users");
  const roleField = users.fields.getByName("role");
  if (roleField && Array.isArray(roleField.values)) {
    if (roleField.values.indexOf("guest") === -1) {
      roleField.values.push("guest");
    }
  }
  if (users.authToken) {
    users.authToken.duration = 2592000;
  }
  app.save(users);

  // 2. Add updated_by audit field + enforce read-only API rules for guest on gate_transactions
  const gateTransactions = app.findCollectionByNameOrId("gate_transactions");
  if (!gateTransactions.fields.getByName("updated_by")) {
    gateTransactions.fields.add(
      new Field({
        name: "updated_by",
        type: "text",
        required: false,
      })
    );
  }
  const writeRule = '@request.auth.id != "" && @request.auth.role != "guest"';
  gateTransactions.createRule = writeRule;
  gateTransactions.updateRule = writeRule;
  gateTransactions.deleteRule = writeRule;
  app.save(gateTransactions);

  // 3. Enforce read-only API rules for guest on container_items
  const containerItems = app.findCollectionByNameOrId("container_items");
  containerItems.createRule = writeRule;
  containerItems.updateRule = writeRule;
  containerItems.deleteRule = writeRule;
  app.save(containerItems);

  // 4. Create default read-only guest account if not present yet
  let guestExists = false;
  try {
    const existing = app.findAuthRecordByEmail("users", "tamu@gate.rilah.site");
    if (existing) guestExists = true;
  } catch (_) {
    guestExists = false;
  }

  if (!guestExists) {
    const guestRecord = new Record(users);
    guestRecord.setEmail("tamu@gate.rilah.site");
    guestRecord.setPassword("Tamu#Gate2027!");
    guestRecord.set("name", "Tamu");
    guestRecord.set("role", "guest");
    guestRecord.setVerified(true);
    app.save(guestRecord);
  }
}, (app) => {
  try {
    const writeRule = '@request.auth.id != ""';
    const gateTransactions = app.findCollectionByNameOrId("gate_transactions");
    gateTransactions.createRule = writeRule;
    gateTransactions.updateRule = writeRule;
    gateTransactions.deleteRule = writeRule;
    const f = gateTransactions.fields.getByName("updated_by");
    if (f) gateTransactions.fields.removeById(f.id);
    app.save(gateTransactions);
  } catch (_) {}

  try {
    const writeRule = '@request.auth.id != ""';
    const containerItems = app.findCollectionByNameOrId("container_items");
    containerItems.createRule = writeRule;
    containerItems.updateRule = writeRule;
    containerItems.deleteRule = writeRule;
    app.save(containerItems);
  } catch (_) {}
});
