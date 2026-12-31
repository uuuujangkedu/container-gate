/// <reference path="../pb_data/types.d.ts" />

migrate((app) => {
  const gateTx = app.findCollectionByNameOrId("gate_transactions");
  if (!gateTx.fields.getByName("is_shared_to_wa")) {
    gateTx.fields.add(
      new Field({
        name: "is_shared_to_wa",
        type: "bool",
        required: false,
      })
    );
    app.save(gateTx);
  }
}, (app) => {
  try {
    const gateTx = app.findCollectionByNameOrId("gate_transactions");
    const f = gateTx.fields.getByName("is_shared_to_wa");
    if (f) {
      gateTx.fields.removeById(f.id);
      app.save(gateTx);
    }
  } catch (_) {}
});
