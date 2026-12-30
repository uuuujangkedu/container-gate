/// <reference path="../pb_data/types.d.ts" />

migrate((app) => {
  const containerItems = app.findCollectionByNameOrId("container_items");
  if (!containerItems.fields.getByName("container_type")) {
    containerItems.fields.add(
      new Field({
        name: "container_type",
        type: "text",
        required: false,
      })
    );
    app.save(containerItems);
  }
}, (app) => {
  try {
    const containerItems = app.findCollectionByNameOrId("container_items");
    const field = containerItems.fields.getByName("container_type");
    if (field) {
      containerItems.fields.removeById(field.id);
      app.save(containerItems);
    }
  } catch (_) {}
});
