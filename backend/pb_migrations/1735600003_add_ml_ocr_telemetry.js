/// <reference path="../pb_data/types.d.ts" />

migrate((app) => {
  const gateTx = app.findCollectionByNameOrId("gate_transactions");
  let txChanged = false;

  if (!gateTx.fields.getByName("raw_ocr_plate")) {
    gateTx.fields.add(
      new Field({
        name: "raw_ocr_plate",
        type: "text",
        required: false,
      })
    );
    txChanged = true;
  }
  if (!gateTx.fields.getByName("was_plate_corrected")) {
    gateTx.fields.add(
      new Field({
        name: "was_plate_corrected",
        type: "bool",
        required: false,
      })
    );
    txChanged = true;
  }
  if (txChanged) {
    app.save(gateTx);
  }

  const containerItems = app.findCollectionByNameOrId("container_items");
  let itemChanged = false;

  if (!containerItems.fields.getByName("raw_ocr_container")) {
    containerItems.fields.add(
      new Field({
        name: "raw_ocr_container",
        type: "text",
        required: false,
      })
    );
    itemChanged = true;
  }
  if (!containerItems.fields.getByName("raw_ocr_iso")) {
    containerItems.fields.add(
      new Field({
        name: "raw_ocr_iso",
        type: "text",
        required: false,
      })
    );
    itemChanged = true;
  }
  if (!containerItems.fields.getByName("was_container_corrected")) {
    containerItems.fields.add(
      new Field({
        name: "was_container_corrected",
        type: "bool",
        required: false,
      })
    );
    itemChanged = true;
  }
  if (itemChanged) {
    app.save(containerItems);
  }
}, (app) => {
  try {
    const gateTx = app.findCollectionByNameOrId("gate_transactions");
    ["raw_ocr_plate", "was_plate_corrected"].forEach((name) => {
      const f = gateTx.fields.getByName(name);
      if (f) gateTx.fields.removeById(f.id);
    });
    app.save(gateTx);
  } catch (_) {}

  try {
    const containerItems = app.findCollectionByNameOrId("container_items");
    ["raw_ocr_container", "raw_ocr_iso", "was_container_corrected"].forEach((name) => {
      const f = containerItems.fields.getByName(name);
      if (f) containerItems.fields.removeById(f.id);
    });
    app.save(containerItems);
  } catch (_) {}
});
