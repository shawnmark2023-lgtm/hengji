import assert from "node:assert/strict";
import { test } from "node:test";
import { OAuthStateStore } from "../src/oauth-state.js";

test("OAuth state is one-time, bound to connector and exact redirect URI", () => {
  const store = new OAuthStateStore(60_000, () => 1000);
  const started = store.create("alipay-sandbox", "hengji://oauth/callback");

  assert.equal(store.consume("wechat-pay-sandbox", started.state, "hengji://oauth/callback"), undefined);
  assert.equal(store.consume("alipay-sandbox", started.state, "hengji://wrong"), undefined);
  assert.equal(store.consume("alipay-sandbox", started.state, "hengji://oauth/callback")?.flowId, started.flowId);
  assert.equal(store.consume("alipay-sandbox", started.state, "hengji://oauth/callback"), undefined);
});

test("OAuth state expires", () => {
  let now = 1000;
  const store = new OAuthStateStore(100, () => now);
  const started = store.create("alipay-sandbox", "hengji://oauth/callback");
  now += 101;

  assert.equal(store.consume("alipay-sandbox", started.state, "hengji://oauth/callback"), undefined);
  assert.equal(store.size, 0);
});

test("OAuth state enforces maxPending bound by evicting oldest flow", () => {
  const store = new OAuthStateStore(60_000, () => 1000, 2);
  const first = store.create("alipay-sandbox", "hengji://oauth/callback");
  const second = store.create("alipay-sandbox", "hengji://oauth/callback");
  const third = store.create("alipay-sandbox", "hengji://oauth/callback");

  assert.equal(store.size, 2);
  assert.equal(store.consume("alipay-sandbox", first.state, "hengji://oauth/callback"), undefined);
  assert.equal(store.consume("alipay-sandbox", second.state, "hengji://oauth/callback")?.flowId, second.flowId);
  assert.equal(store.consume("alipay-sandbox", third.state, "hengji://oauth/callback")?.flowId, third.flowId);
});

test("OAuth state prunes monotonic expired prefix and falls back safely on clock rewind", () => {
  let now = 1000;
  const store = new OAuthStateStore(100, () => now, 100);
  const first = store.create("alipay-sandbox", "hengji://oauth/callback");
  now = 1050;
  const second = store.create("alipay-sandbox", "hengji://oauth/callback");
  now = 1020; // rewind forces non-monotonic safe sweep
  const rewound = store.create("alipay-sandbox", "hengji://oauth/callback");
  now = 1130; // first (exp 1100) and rewound (exp 1120) expired, second (exp 1150) stays live
  assert.equal(store.consume("alipay-sandbox", first.state, "hengji://oauth/callback"), undefined);
  assert.equal(store.consume("alipay-sandbox", rewound.state, "hengji://oauth/callback"), undefined);
  assert.equal(store.consume("alipay-sandbox", second.state, "hengji://oauth/callback")?.flowId, second.flowId);
  assert.equal(store.size, 0);
});
