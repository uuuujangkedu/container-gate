/// <reference path="../pb_data/types.d.ts" />

migrate((app) => {
  // 1. Add active_android_session field to users for single-session officer enforcement
  const users = app.findCollectionByNameOrId("users");
  if (!users.fields.getByName("active_android_session")) {
    users.fields.add(
      new Field({
        name: "active_android_session",
        type: "text",
        required: false,
      })
    );
    app.save(users);
  }

  // 2. Create login_events collection for real-time login alerts & Admin login audit log
  try {
    app.findCollectionByNameOrId("login_events");
  } catch (_) {
    const loginEvents = new Collection({
      name: "login_events",
      type: "base",
      listRule: '@request.auth.id != "" && (user = @request.auth.id || @request.auth.role = "admin")',
      viewRule: '@request.auth.id != "" && (user = @request.auth.id || @request.auth.role = "admin")',
      createRule: null,
      updateRule: null,
      deleteRule: null,
      fields: [
        {
          name: "user",
          type: "relation",
          required: true,
          collectionId: users.id,
          cascadeDelete: true,
          maxSelect: 1,
        },
        {
          name: "user_name",
          type: "text",
          required: false,
        },
        {
          name: "user_email",
          type: "text",
          required: false,
        },
        {
          name: "user_role",
          type: "text",
          required: false,
        },
        {
          name: "client_type",
          type: "text",
          required: true,
        },
        {
          name: "device_label",
          type: "text",
          required: false,
        },
        {
          name: "ip_address",
          type: "text",
          required: false,
        },
        {
          name: "session_id",
          type: "text",
          required: true,
        },
        {
          name: "created",
          type: "autodate",
          onCreate: true,
          onUpdate: false,
        },
      ],
      indexes: [
        "CREATE INDEX idx_login_events_user_created ON login_events (user, created)",
      ],
    });
    app.save(loginEvents);
  }
}, (app) => {
  try {
    const col = app.findCollectionByNameOrId("login_events");
    app.delete(col);
  } catch (_) {}

  try {
    const users = app.findCollectionByNameOrId("users");
    const f = users.fields.getByName("active_android_session");
    if (f) {
      users.fields.removeById(f.id);
      app.save(users);
    }
  } catch (_) {}
});
