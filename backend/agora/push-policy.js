"use strict";
const { createHash } = require("node:crypto");
const validUid = v => typeof v === "string" && /^[A-Za-z0-9_-]{1,128}$/.test(v);
const validDevice = v => typeof v === "string" && /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i.test(v);
const validToken = v => typeof v === "string" && v.length >= 20 && v.length <= 4096 && !/\s/.test(v);
function alertRecipients(members, author, ...excluded) {
  if (!Array.isArray(members) || !validUid(author) || !members.includes(author)) return [];
  const skip = new Set([author, ...excluded.flatMap(list => Array.isArray(list) ? list : [])]);
  return [...new Set(members)].filter(uid => validUid(uid) && !skip.has(uid));
}
function eventId(kind, id) { return createHash("sha256").update(kind + ":" + id).digest("hex"); }
module.exports = { validUid, validDevice, validToken, alertRecipients, eventId };
