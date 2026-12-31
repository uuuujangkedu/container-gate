/// <reference path="../pb_data/types.d.ts" />

migrate((app) => {
  // 1. Lock down users collection: disable public self-registration and self-deletion,
  //    and prevent users from modifying their own `role` field.
  const users = app.findCollectionByNameOrId("users");
  users.listRule = "id = @request.auth.id";
  users.viewRule = "id = @request.auth.id";
  users.createRule = null;
  users.deleteRule = null;
  users.updateRule = "id = @request.auth.id && (@request.body.role:isset = false || @request.body.role = role)";
  app.save(users);

  // 2. Enable built-in PocketBase rate limiting to protect auth and API endpoints
  const settings = app.settings();
  settings.rateLimits.enabled = true;
  app.save(settings);
}, (app) => {
  try {
    const users = app.findCollectionByNameOrId("users");
    users.createRule = "";
    users.deleteRule = "id = @request.auth.id";
    users.updateRule = "id = @request.auth.id";
    app.save(users);
  } catch (_) {}

  try {
    const settings = app.settings();
    settings.rateLimits.enabled = false;
    app.save(settings);
  } catch (_) {}
});
