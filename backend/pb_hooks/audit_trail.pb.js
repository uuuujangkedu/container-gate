/// <reference path="../pb_data/types.d.ts" />

// Automatically stamp `updated_by` on substantive transaction edits (not WA toggle or unchanged re-syncs)
onRecordUpdateRequest((e) => {
  if (!e.auth || e.hasSuperuserAuth()) {
    return e.next();
  }
  const orig = e.record.original();
  if (!orig) {
    return e.next();
  }

  const fields = [
    "license_plate",
    "direction",
    "shift_date",
    "display_time",
    "shift_type",
    "officer_name",
  ];

  let changed = false;
  for (let i = 0; i < fields.length; i++) {
    const f = fields[i];
    if (String(e.record.getString(f) || "") !== String(orig.getString(f) || "")) {
      changed = true;
      break;
    }
  }

  if (changed) {
    const editor = String(e.auth.getString("name") || "").trim() || String(e.auth.email() || "").trim();
    if (editor) {
      e.record.set("updated_by", editor);
    }
  }

  return e.next();
}, "gate_transactions");

// Also stamp parent gate_transactions.updated_by when a container item is edited after initial creation
onRecordUpdateRequest((e) => {
  const res = e.next();
  if (!e.auth || e.hasSuperuserAuth()) {
    return res;
  }
  try {
    const orig = e.record.original();
    const fields = ["container_number", "iso_code", "size_feet", "load_status", "container_type"];
    let changed = false;
    if (orig) {
      for (let i = 0; i < fields.length; i++) {
        const f = fields[i];
        if (String(e.record.getString(f) || "") !== String(orig.getString(f) || "")) {
          changed = true;
          break;
        }
      }
    }
    if (changed) {
      const txId = String(e.record.getString("transaction") || "").trim();
      const editor = String(e.auth.getString("name") || "").trim() || String(e.auth.email() || "").trim();
      if (txId && editor) {
        const tx = $app.findRecordById("gate_transactions", txId);
        tx.set("updated_by", editor);
        $app.save(tx);
      }
    }
  } catch (_) {
    // Non-blocking audit trail update
  }
  return res;
}, "container_items");

onRecordDeleteRequest((e) => {
  const txId = String(e.record.getString("transaction") || "").trim();
  const res = e.next();
  if (!e.auth || e.hasSuperuserAuth()) {
    return res;
  }
  try {
    const editor = String(e.auth.getString("name") || "").trim() || String(e.auth.email() || "").trim();
    if (txId && editor) {
      const tx = $app.findRecordById("gate_transactions", txId);
      tx.set("updated_by", editor);
      $app.save(tx);
    }
  } catch (_) {
    // Ignore when parent transaction itself is being deleted
  }
  return res;
}, "container_items");
