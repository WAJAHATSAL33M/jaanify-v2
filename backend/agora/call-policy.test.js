"use strict";
const test = require("node:test");
const assert = require("node:assert/strict");
const p = require("./call-policy");
const ringing = { callerUid: "alice", calleeUid: "bob", status: "ringing", ringUntil: 1000 };
test("only callee accepts or declines a live incoming call", () => {
  assert.equal(p.transition(ringing, "alice", "accept", 100), null);
  assert.equal(p.transition(ringing, "mallory", "accept", 100), null);
  assert.equal(p.transition(ringing, "bob", "accept", 100).status, "active");
  assert.equal(p.transition(ringing, "bob", "decline", 100).status, "declined");
});
test("expired and unaccepted calls cannot issue media tokens", () => {
  assert.equal(p.canIssueToken(ringing, "bob", 100), false);
  assert.equal(p.transition(ringing, "bob", "accept", 1000), null);
  assert.equal(p.effectiveStatus(ringing, 1000), "missed");
});
test("active tokens are limited to the two participants and expiry", () => {
  const call = { ...ringing, ...p.transition(ringing, "bob", "accept", 100) };
  assert.equal(p.canIssueToken(call, "alice", 101), true);
  assert.equal(p.canIssueToken(call, "bob", 101), true);
  assert.equal(p.canIssueToken(call, "mallory", 101), false);
  assert.equal(p.canIssueToken(call, "bob", call.activeUntil), false);
  assert.equal(p.transition(call, "bob", "end", 101).status, "ended");
});

test("one participant cannot extend the other participant's heartbeat lease", () => {
  const active = { ...ringing, ...p.transition(ringing, "bob", "accept", 100) };
  const touched = { ...active, ...p.heartbeat(active, "alice", 15000) };
  assert.equal(p.leaseUntil(touched), 60100);
  assert.equal(p.effectiveStatus(touched, 60100), "ended");
  assert.equal(p.canIssueToken(touched, "alice", 60100), false);
  assert.equal(p.heartbeat(touched, "mallory", 20000), null);
  assert.equal(p.heartbeat(touched, "bob", 60100), null);
});
