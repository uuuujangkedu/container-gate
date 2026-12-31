/// <reference path="../pb_data/types.d.ts" />

migrate((app) => {
  const gateTransactions = app.findCollectionByNameOrId("gate_transactions");

  if (!gateTransactions.fields.getByName("deleted_at")) {
    gateTransactions.fields.add(
      new Field({
        name: "deleted_at",
        type: "text",
        required: false,
      })
    );
  }

  if (!gateTransactions.fields.getByName("deleted_by")) {
    gateTransactions.fields.add(
      new Field({
        name: "deleted_by",
        type: "text",
        required: false,
      })
    );
  }

  const idxSql = "CREATE INDEX idx_gate_transactions_deleted_at ON gate_transactions (deleted_at)";
  if (Array.isArray(gateTransactions.indexes) && gateTransactions.indexes.indexOf(idxSql) === -1) {
    gateTransactions.indexes.push(idxSql);
  }

  app.save(gateTransactions);
}, (app) => {
  try {
    const gateTransactions = app.findCollectionByNameOrId("gate_transactions");
    const f1 = gateTransactions.fields.getByName("deleted_at");
    if (f1) gateTransactions.fields.removeById(f1.id);
    const f2 = gateTransactions.fields.getByName("deleted_by");
    if (f2) gateTransactions.fields.removeById(f2.id);
    app.save(gateTransactions);
  } catch (_) {}
});
