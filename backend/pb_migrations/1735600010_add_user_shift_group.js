/// <reference path="../pb_data/types.d.ts" />

migrate((app) => {
  const users = app.findCollectionByNameOrId("users");

  if (!users.fields.getByName("shift_group")) {
    users.fields.add(
      new Field({
        name: "shift_group",
        type: "text",
        required: false,
      })
    );
    app.save(users);
  }
}, (app) => {
  try {
    const users = app.findCollectionByNameOrId("users");
    const f = users.fields.getByName("shift_group");
    if (f) {
      users.fields.removeById(f.id);
      app.save(users);
    }
  } catch (_) {}
});
