"use strict";
const VALID_ID = /^[A-Za-z0-9_-]{1,128}$/;
const RING_MS = 45000;
const MAX_CALL_MS = 2 * 60 * 60 * 1000;
const tokenSeconds = 300;
function validId(value) { return typeof value === "string" && VALID_ID.test(value); }
function isParticipant(call, uid) {
  return !!call && validId(uid) && (uid === call.callerUid || uid === call.calleeUid);
}
function effectiveStatus(call, now) {
  if (call.status === "ringing" && now >= call.ringUntil) return "missed";
  if (call.status === "active" && now >= call.activeUntil) return "ended";
  return call.status;
}
function transition(call, uid, action, now) {
  if (!isParticipant(call, uid)) return null;
  const status = effectiveStatus(call, now);
  if (status === "ringing" && action === "accept" && uid === call.calleeUid)
    return { status: "active", startedAt: now, activeUntil: now + MAX_CALL_MS };
  if (status === "ringing" && action === "decline" && uid === call.calleeUid)
    return { status: "declined", endedAt: now };
  if (status === "ringing" && action === "end" && uid === call.callerUid)
    return { status: "missed", endedAt: now };
  if (status === "active" && action === "end") return { status: "ended", endedAt: now };
  return null;
}
function canIssueToken(call, uid, now) {
  return isParticipant(call, uid) && effectiveStatus(call, now) === "active";
}
module.exports = { validId, RING_MS, tokenSeconds, isParticipant, effectiveStatus, transition, canIssueToken };
