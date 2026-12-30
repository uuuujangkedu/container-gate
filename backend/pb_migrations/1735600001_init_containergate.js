/// <reference path="../pb_data/types.d.ts" />

migrate((app) => {
  // 1. Extend built-in users auth collection with `role` ("officer" | "planner")
  const users = app.findCollectionByNameOrId("users");
  if (!users.fields.getByName("role")) {
    users.fields.add(
      new Field({
        name: "role",
        type: "text",
        required: false,
      })
    );
    app.save(users);
  }

  // 2. Create gate_transactions collection
  let gateTransactions;
  try {
    gateTransactions = app.findCollectionByNameOrId("gate_transactions");
  } catch (_) {
    gateTransactions = new Collection({
      name: "gate_transactions",
      type: "base",
      listRule: '@request.auth.id != ""',
      viewRule: '@request.auth.id != ""',
      createRule: '@request.auth.id != ""',
      updateRule: '@request.auth.id != ""',
      deleteRule: '@request.auth.id != ""',
      fields: [
        {
          name: "client_tx_id",
          type: "text",
          required: true,
        },
        {
          name: "shift_date",
          type: "text",
          required: true,
        },
        {
          name: "shift_type",
          type: "select",
          required: true,
          maxSelect: 1,
          values: ["PAGI", "MALAM"],
        },
        {
          name: "officer_name",
          type: "text",
          required: true,
        },
        {
          name: "license_plate",
          type: "text",
          required: true,
        },
        {
          name: "direction",
          type: "select",
          required: true,
          maxSelect: 1,
          values: ["IN", "OUT"],
        },
        {
          name: "captured_at",
          type: "text",
          required: true,
        },
        {
          name: "display_time",
          type: "text",
          required: true,
        },
        {
          name: "truck_photo",
          type: "file",
          required: false,
          maxSelect: 1,
          maxSize: 5242880,
          mimeTypes: ["image/jpeg", "image/png", "image/webp"],
          thumbs: ["200x200"],
        },
        {
          name: "is_processed_by_planner",
          type: "bool",
          required: false,
        },
        {
          name: "created",
          type: "autodate",
          onCreate: true,
          onUpdate: false,
        },
        {
          name: "updated",
          type: "autodate",
          onCreate: true,
          onUpdate: true,
        },
      ],
      indexes: [
        "CREATE UNIQUE INDEX idx_gate_transactions_client_tx_id ON gate_transactions (client_tx_id)",
        "CREATE INDEX idx_gate_transactions_shift ON gate_transactions (shift_date, shift_type)",
      ],
    });
    app.save(gateTransactions);
  }

  // 3. Create container_items collection
  try {
    app.findCollectionByNameOrId("container_items");
  } catch (_) {
    const containerItems = new Collection({
      name: "container_items",
      type: "base",
      listRule: '@request.auth.id != ""',
      viewRule: '@request.auth.id != ""',
      createRule: '@request.auth.id != ""',
      updateRule: '@request.auth.id != ""',
      deleteRule: '@request.auth.id != ""',
      fields: [
        {
          name: "client_item_id",
          type: "text",
          required: true,
        },
        {
          name: "transaction",
          type: "relation",
          required: true,
          collectionId: gateTransactions.id,
          cascadeDelete: true,
          maxSelect: 1,
        },
        {
          name: "sequence_order",
          type: "number",
          required: true,
          min: 1,
          max: 2,
          onlyInt: true,
        },
        {
          name: "container_number",
          type: "text",
          required: true,
        },
        {
          name: "iso_code",
          type: "text",
          required: false,
        },
        {
          name: "size_feet",
          type: "select",
          required: true,
          maxSelect: 1,
          values: ["20'", "40'"],
        },
        {
          name: "load_status",
          type: "select",
          required: true,
          maxSelect: 1,
          values: ["FL", "MT"],
        },
        {
          name: "is_iso_valid",
          type: "bool",
          required: false,
        },
        {
          name: "container_photo",
          type: "file",
          required: false,
          maxSelect: 1,
          maxSize: 5242880,
          mimeTypes: ["image/jpeg", "image/png", "image/webp"],
          thumbs: ["200x200"],
        },
        {
          name: "created",
          type: "autodate",
          onCreate: true,
          onUpdate: false,
        },
        {
          name: "updated",
          type: "autodate",
          onCreate: true,
          onUpdate: true,
        },
      ],
      indexes: [
        "CREATE UNIQUE INDEX idx_container_items_client_item_id ON container_items (client_item_id)",
        "CREATE INDEX idx_container_items_transaction ON container_items (transaction)",
      ],
    });
    app.save(containerItems);
  }
}, (app) => {
  try {
    const items = app.findCollectionByNameOrId("container_items");
    app.delete(items);
  } catch (_) {}

  try {
    const tx = app.findCollectionByNameOrId("gate_transactions");
    app.delete(tx);
  } catch (_) {}

  try {
    const users = app.findCollectionByNameOrId("users");
    const roleField = users.fields.getByName("role");
    if (roleField) {
      users.fields.removeById(roleField.id);
      app.save(users);
    }
  } catch (_) {}
});
