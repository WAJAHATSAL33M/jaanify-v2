"use strict";
const test = require("node:test");
const assert = require("node:assert/strict");
const p = require("./push-policy");
test("direct alerts exclude sender, muted, hidden and locked members", () => {
  assert.deepEqual(p.alertRecipients(["a","b","c","d","e","b"],"a",["c"],["d"],["e"]),["b"]);
});
test("unauthorized author cannot trigger an alert to conversation members", () => {
  assert.deepEqual(p.alertRecipients(["a","b"],"other"),[]);
  assert.deepEqual(p.alertRecipients(null,"a"),[]);
});
test("event identifiers are stable, bounded and separated by kind", () => {
  assert.match(p.eventId("chat","event"), /(^[0-9a-f]{64}$)/);
  assert.equal(p.eventId("chat","event"),p.eventId("chat","event"));
  assert.notEqual(p.eventId("call","event"),p.eventId("chat","event"));
});
test("registration validates IDs and tokens", () => {
  assert.equal(p.validDevice("b9293b91-adc4-49d1-87a7-20d11ed89faa"),true);
  assert.equal(p.validDevice("../bad"),false);
  assert.equal(p.validToken("hello"),false);
  assert.equal(p.validToken("some-long-valid-looking-token"),true);
});
