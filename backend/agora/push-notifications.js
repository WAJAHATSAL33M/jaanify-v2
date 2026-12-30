"use strict";
const { createHash } = require("node:crypto");
const { FieldValue, getFirestore } = require("firebase-admin/firestore");
const { getMessaging } = require("firebase-admin/messaging");
const { onCall, HttpsError } = require("firebase-functions/v2/https");
const { onDocumentCreated, onDocumentWritten } = require("firebase-functions/v2/firestore");
const { alertRecipients, eventId, validDevice, validToken, validUid } = require("./push-policy");
const options = { region: "us-central1", enforceAppCheck: true, maxInstances: 5 };
const trigger = document => ({ document, region: "us-central1", maxInstances: 5 });
const db = () => getFirestore();
const devices = uid => db().collection("nativePushDevices").doc(uid).collection("devices");
const legacyDevice = (uid, id) => db().collection("pushTokens").doc(uid).collection("devices").doc(id);
const staleCodes = new Set(["messaging/invalid-registration-token", "messaging/registration-token-not-registered"]);

function user(request) {
  const uid = request.auth?.uid;
  if (!validUid(uid)) throw new HttpsError("unauthenticated", "Sign in again.");
  return uid;
}
function device(request) {
  const id = request.data?.deviceId;
  if (!validDevice(id)) throw new HttpsError("invalid-argument", "Invalid device registration.");
  return id;
}

// Secure native registrations are separate from the old web/Capacitor token
// collection; only these callables may write them. Migration removes the
// corresponding old registration in the same transaction.
exports.nativeRegisterPush = onCall(options, async request => {
  const uid = user(request);
  const id = device(request);
  const token = request.data?.token;
  if (!validToken(token)) throw new HttpsError("invalid-argument", "Invalid registration token.");
  const ref = devices(uid).doc(id);
  const ownerRef = db().collection("nativePushTokenOwners").doc(createHash("sha256").update(token).digest("hex"));
  await db().runTransaction(async tx => {
    const [current, registrations, owner] = await Promise.all([tx.get(ref), tx.get(devices(uid).limit(51)), tx.get(ownerRef)]);
    if (!current.exists && registrations.size >= 50) throw new HttpsError("resource-exhausted", "Too many registered devices.");
    const prior = owner.data();
    const oldToken = current.data()?.token;
    const obsoleteRef = validToken(oldToken) && oldToken !== token ? db().collection("nativePushTokenOwners").doc(createHash("sha256").update(oldToken).digest("hex")) : null;
    const obsolete = obsoleteRef ? (await tx.get(obsoleteRef)).data() : null;
    // A token belongs to one registration, including when a phone changes accounts.
    if (prior && validUid(prior.uid) && validDevice(prior.deviceId) && (prior.uid !== uid || prior.deviceId !== id)) {
      const oldRef = devices(prior.uid).doc(prior.deviceId);
      const old = await tx.get(oldRef);
      if (old.data()?.token === token) tx.delete(oldRef);
    }
    if (obsoleteRef && obsolete?.uid === uid && obsolete?.deviceId === id) tx.delete(obsoleteRef);
    tx.set(ref, { token, platform: "android", updatedAt: FieldValue.serverTimestamp() });
    tx.set(ownerRef, { uid, deviceId: id, updatedAt: FieldValue.serverTimestamp() });
    tx.delete(legacyDevice(uid, id));
  });
  return { registered: true };
});

exports.nativeUnregisterPush = onCall(options, async request => {
  const uid = user(request);
  const id = device(request);
  const ref = devices(uid).doc(id);
  await db().runTransaction(async tx => {
    const current = (await tx.get(ref)).data();
    if (validToken(current?.token)) {
      const ownerRef = db().collection("nativePushTokenOwners").doc(createHash("sha256").update(current.token).digest("hex"));
      const owner = (await tx.get(ownerRef)).data();
      if (owner?.uid === uid && owner?.deviceId === id) tx.delete(ownerRef);
    }
    tx.delete(ref);
    tx.delete(legacyDevice(uid, id));
  });
  return { removed: true };
});

async function removeInvalid(doc, token) {
  await db().runTransaction(async tx => {
    const current = await tx.get(doc.ref);
    if (current.data()?.token !== token) return;
    if (doc.ref.path.startsWith("nativePushDevices/")) {
      const ownerRef = db().collection("nativePushTokenOwners").doc(createHash("sha256").update(token).digest("hex"));
      const owner = (await tx.get(ownerRef)).data();
      if (owner?.uid === doc.ref.parent.parent.id && owner?.deviceId === doc.id) tx.delete(ownerRef);
    }
    tx.delete(doc.ref);
  });
}
async function optedIn(uid, setting) {
  if (!setting) return true;
  const preferences = await db().doc("userSettings/" + uid).get();
  return preferences.data()?.[setting] !== false;
}

async function dispatch(uid, data, setting, ttl = 24 * 60 * 60 * 1000, includeLegacy = false) {
  if (!validUid(uid) || !await optedIn(uid, setting)) return;
  const snapshots = await Promise.all([devices(uid).limit(50).get(), ...(includeLegacy ? [db().collection("pushTokens").doc(uid).collection("devices").limit(50).get()] : [])]);
  const records = new Map();
  const now = Date.now();
  for (const snapshot of snapshots) for (const doc of snapshot.docs) {
    const value = doc.data();
    const updated = value.updatedAt?.toMillis?.() ?? 0;
    if (value.platform !== "android" || !validToken(value.token) || updated < now - 45 * 86400000) continue;
    const docs = records.get(value.token) || [];
    docs.push(doc);
    records.set(value.token, docs);
  }
  const tokens = [...records.keys()];
  if (!tokens.length || ttl < 1000) return;
  const response = await getMessaging().sendEachForMulticast({
    tokens, data: { ...data, recipientUid: uid },
    android: { priority: "high", ttl: Math.min(ttl, 24 * 60 * 60 * 1000) }
  });
  await Promise.all(response.responses.flatMap((result, index) => !result.success && staleCodes.has(result.error?.code)
    ? (records.get(tokens[index]) || []).map(doc => removeInvalid(doc, tokens[index])) : []));
}
async function activity(event, uids, kind, routeId, setting) {
  if (!event.id) return;
  const data = { protocol: "native_alert_v1", eventId: eventId(kind, event.id), kind, routeId: routeId || "", createdAt: String(Date.now()) };
  await Promise.all([...new Set(uids)].filter(validUid).slice(0, 100).map(uid => dispatch(uid, data, setting)));
}
exports.nativeDirectMessagePush = onDocumentCreated(trigger("directChats/{chatId}/messages/{messageId}"), async event => {
  const message = event.data?.data();
  if (!message || message.deletedForEveryone === true) return;
  const thread = (await db().doc("directChats/" + event.params.chatId).get()).data();
  if (!thread) return;
  await activity(event, alertRecipients(thread.participants, message.author, thread.mutedBy, thread.hiddenBy, thread.lockedBy),
    "direct_chat", event.params.chatId, "chatAlerts");
});
exports.nativeGroupMessagePush = onDocumentCreated(trigger("groupChats/{groupId}/messages/{messageId}"), async event => {
  const message = event.data?.data();
  if (!message || message.deletedForEveryone === true) return;
  const group = (await db().doc("groupChats/" + event.params.groupId).get()).data();
  if (!group) return;
  await activity(event, alertRecipients(group.memberUids, message.author, group.mutedBy, group.hiddenBy, group.lockedBy),
    "group_chat", "", "chatAlerts");
});
exports.nativePartnerMessagePush = onDocumentCreated(trigger("couples/{coupleId}/messages/{messageId}"), async event => {
  const message = event.data?.data();
  if (!message || message.deletedForEveryone === true) return;
  const couple = (await db().doc("couples/" + event.params.coupleId).get()).data();
  if (!couple || couple.active !== true) return;
  await activity(event, alertRecipients([couple.first, couple.second], message.author), "partner_chat", "", "chatAlerts");
});
exports.nativePartnerInvitationPush = onDocumentCreated(trigger("coupleInvites/{recipientUid}/incoming/{senderUid}"), async event => {
  await activity(event, [event.params.recipientUid], "partner_invite", "", "partnerAlerts");
});
exports.nativePartnerSeparationPush = onDocumentWritten(trigger("couples/{coupleId}/separation/current"), async event => {
  const current = event.data?.after.data();
  const previous = event.data?.before.data();
  if (!current || current.status !== "pending" || (previous?.status === "pending" && previous?.createdAt?.toMillis?.() === current.createdAt?.toMillis?.())) return;
  const couple = (await db().doc("couples/" + event.params.coupleId).get()).data();
  if (!couple || couple.active !== true) return;
  await activity(event, alertRecipients([couple.first, couple.second], current.requestedBy), "partner_activity", "", "partnerAlerts");
});

// Reuse the same sender for native Agora calls. Legacy registrations are
// included temporarily for older private test builds, deduplicated by token.
exports.sendNativeCallPush = async (uid, callId, ringUntil) => dispatch(uid,
  { kind: "native_call", nativeCallId: callId, ringUntil: String(ringUntil) }, "callAlerts", ringUntil - Date.now(), true);
