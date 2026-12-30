"use strict";
// Isolated, staging-only callable foundation. Do not deploy over the legacy
// functions codebase or grant client write permissions to these collections.
const { initializeApp } = require("firebase-admin/app");
const { getFirestore } = require("firebase-admin/firestore");
const { onCall, HttpsError } = require("firebase-functions/v2/https");
const { onDocumentCreated } = require("firebase-functions/v2/firestore");
const { getMessaging } = require("firebase-admin/messaging");
const { defineSecret, defineString } = require("firebase-functions/params");
const { RtcTokenBuilder, RtcRole } = require("agora-token");
const policy = require("./call-policy");

initializeApp();
const db = getFirestore();
const agoraAppId = defineString("AGORA_APP_ID", { default: "212bb60686204cd597909b44cdb3b8d6" });
const certificate = defineSecret("AGORA_APP_CERTIFICATE");
const options = { region: "us-central1", maxInstances: 5, enforceAppCheck: true };
const callRef = id => db.collection("nativeCallSessions").doc(id);
const busyRef = uid => db.collection("nativeCallLocks").doc(uid);
function authUid(request) {
  if (!policy.validId(request.auth?.uid)) throw new HttpsError("unauthenticated", "Sign in again.");
  return request.auth.uid;
}
function validatedId(value) {
  if (!policy.validId(value)) throw new HttpsError("invalid-argument", "Invalid identifier.");
  return value;
}
function requireParticipant(call, uid) {
  if (!policy.isParticipant(call, uid)) throw new HttpsError("not-found", "Call unavailable.");
}
function view(id, call, now) {
  return { id, type: call.type, callerUid: call.callerUid, calleeUid: call.calleeUid,
    status: policy.effectiveStatus(call, now), ringUntil: call.ringUntil,
    startedAt: call.startedAt || null, callerName: call.callerName || "Jaanify member",
    calleeName: call.calleeName || "Jaanify member" };
}

// Server-created calls are deliberately not compatible with old WebRTC offer/answer
// documents. A conversation must already exist between the two participants.
exports.nativeStartCall = onCall(options, async request => {
  const uid = authUid(request);
  const peer = validatedId(request.data?.peerUid);
  const type = request.data?.type;
  if (peer === uid || !["audio", "video"].includes(type)) throw new HttpsError("invalid-argument", "Invalid call.");
  const threadId = [uid, peer].sort().join("__");
  const ref = db.collection("nativeCallSessions").doc();
  return db.runTransaction(async tx => {
    const now = Date.now();
    const rateRef = db.collection("nativeCallRate").doc(uid);
    const [thread, a, b, rate] = await tx.getAll(db.collection("directChats").doc(threadId), busyRef(uid), busyRef(peer), rateRef);
    if ((rate.data()?.nextAt || 0) > now) throw new HttpsError("resource-exhausted", "Wait before trying another call.");
    const members = thread.data()?.participants;
    if (!Array.isArray(members) || members.length !== 2 || !members.includes(uid) || !members.includes(peer))
      throw new HttpsError("permission-denied", "Start a direct conversation first.");
    if ([a, b].some(lock => (lock.data()?.until || 0) > now)) throw new HttpsError("failed-precondition", "A participant is busy.");
    const threadData = thread.data();
    if ([uid, peer].some(member => [threadData.hiddenBy, threadData.lockedBy].some(list => Array.isArray(list) && list.includes(member))))
      throw new HttpsError("permission-denied", "This conversation is protected.");
    const name = member => typeof threadData.participantNames?.[member] === "string" ? threadData.participantNames[member].slice(0,100) : "Jaanify member";
    const call = { callerUid: uid, calleeUid: peer, callerName: name(uid), calleeName: name(peer), type, status: "ringing", channel: "jn_" + ref.id,
      createdAt: now, ringUntil: now + policy.RING_MS };
    tx.create(ref, call);
    tx.set(rateRef, { nextAt: now + 10000 });
    for (const member of [uid, peer]) tx.set(busyRef(member), { callId: ref.id, until: call.ringUntil });
    return view(ref.id, call, now);
  });
});

exports.nativeCallStatus = onCall(options, async request => {
  const uid = authUid(request);
  const id = validatedId(request.data?.callId);
  return db.runTransaction(async tx => {
    const now = Date.now();
    const ref = callRef(id);
    const call = (await tx.get(ref)).data();
    requireParticipant(call, uid);
    const patch = policy.heartbeat(call, uid, now);
    if (!patch) return view(id, call, now);
    const locks = await tx.getAll(busyRef(call.callerUid), busyRef(call.calleeUid));
    if (locks.some(lock => lock.data()?.callId !== id)) return view(id, { ...call, status: "ended" }, now);
    const updated = { ...call, ...patch };
    tx.update(ref, patch);
    for (const lock of locks) tx.update(lock.ref, { until: policy.leaseUntil(updated) });
    return view(id, updated, now);
  });
});

exports.nativeCallAction = onCall(options, async request => {
  const uid = authUid(request);
  const id = validatedId(request.data?.callId);
  const action = request.data?.action;
  if (!["accept", "decline", "end"].includes(action)) throw new HttpsError("invalid-argument", "Invalid action.");
  return db.runTransaction(async tx => {
    const now = Date.now();
    const ref = callRef(id);
    const call = (await tx.get(ref)).data();
    requireParticipant(call, uid);
    const patch = policy.transition(call, uid, action, now);
    if (!patch) throw new HttpsError("failed-precondition", "Call no longer accepts that action.");
    const locks = await tx.getAll(busyRef(call.callerUid), busyRef(call.calleeUid));
    if (patch.status === "active" && locks.some(lock => lock.data()?.callId !== id))
      throw new HttpsError("failed-precondition", "Call reservation expired.");
    tx.update(ref, patch);
    for (const lock of locks) {
      if (lock.data()?.callId !== id) continue;
      if (patch.status === "active") tx.update(lock.ref, { until: policy.leaseUntil({ ...call, ...patch }) });
      else tx.delete(lock.ref);
    }
    return view(id, { ...call, ...patch }, now);
  });
});

exports.nativeAgoraToken = onCall({ ...options, secrets: [certificate] }, async request => {
  const uid = authUid(request);
  const id = validatedId(request.data?.callId);
  const call = (await callRef(id).get()).data();
  const now = Date.now();
  requireParticipant(call, uid);
  if (!policy.canIssueToken(call, uid, now)) throw new HttpsError("failed-precondition", "Accept the call before joining.");
  const appId = agoraAppId.value();
  const secret = certificate.value();
  if (!/^[a-fA-F0-9]{32}$/.test(appId) || !/^[a-fA-F0-9]{32}$/.test(secret))
    throw new HttpsError("failed-precondition", "Calling service not configured.");
  const ttl = Math.min(policy.tokenSeconds, Math.floor((call.activeUntil - now) / 1000));
  if (ttl < 1) throw new HttpsError("failed-precondition", "Call expired.");
  // A user-account token is bound to this authenticated account, not a client-selected UID/channel.
  const token = RtcTokenBuilder.buildTokenWithUserAccount(appId, secret, call.channel, uid, RtcRole.PUBLISHER, ttl, ttl);
  return { appId, channel: call.channel, account: uid, token, expiresInSeconds: ttl };
});

// Read only the authenticated caller's own current reservation. No client
// access to the private session/lock collections is required.
exports.nativeCurrentCall = onCall(options, async request => {
  const uid = authUid(request);
  const now = Date.now();
  const lock = (await busyRef(uid).get()).data();
  if (!lock || !policy.validId(lock.callId) || lock.until <= now) return { call: null };
  const call = (await callRef(lock.callId).get()).data();
  if (!policy.isParticipant(call, uid) || !["ringing", "active"].includes(policy.effectiveStatus(call, now)))
    return { call: null };
  return { call: view(lock.callId, call, now) };
});

// A generic data-only, short-lived notification wakes a consenting Android
// recipient's app. Opening it does not accept a call or start microphone/camera.
exports.nativeCallRingingPush = onDocumentCreated({ document: "nativeCallSessions/{callId}", region: "us-central1" }, async event => {
  const call = event.data?.data();
  if (!call || call.status !== "ringing" || !policy.validId(call.calleeUid) || Date.now() >= call.ringUntil) return;
  const devices = await db.collection("pushTokens").doc(call.calleeUid).collection("devices").limit(50).get();
  const tokens = [...new Set(devices.docs.map(d => d.data()).filter(d => d.platform === "android" && typeof d.token === "string" && d.token.length > 0).map(d => d.token))];
  if (!tokens.length) return;
  const ttl = Math.max(0, call.ringUntil - Date.now());
  if (ttl < 1000) return;
  await getMessaging().sendEachForMulticast({ tokens, data: { nativeCallId: event.params.callId, kind: "native_call", recipientUid: call.calleeUid, ringUntil: String(call.ringUntil) }, android: { priority: "high", ttl } });
});
