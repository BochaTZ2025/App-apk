const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_trader_123";
const BOB_UID = "bob_trader_456";
const ADMIN_UID = "admin_boaz_789";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

function buildUserProfilePayload(uid, overrides = {}) {
  const ts = new Date(Date.now() - 2000);
  return {
    userId: uid,
    displayName: "Alice Trader",
    email: "alice@example.com",
    tier: "FREE",
    dailyAnalysisCount: 0,
    lastAnalysisDate: "2026-11-27",
    trialActivated: false,
    notificationsEnabled: true,
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

function buildJournalPayload(uid, overrides = {}) {
  const ts = new Date(Date.now() - 2000);
  return {
    userId: uid,
    pair: "XAUUSD",
    timeframe: "M15",
    bias: "BULLISH",
    confidence: 86,
    entryZone: "2656.50 - 2658.00",
    stopLoss: "2649.00",
    tp1: "2670.00",
    tp2: "2684.00",
    riskReward: "1:2.8",
    slPips: 85.0,
    reasoning: ["Demand Order Block mitigation", "Bullish BOS on M15"],
    invalidation: "M15 candle close below 2648.50",
    status: "PENDING",
    session: "LONDON",
    rMultipleResult: 0.0,
    notes: "",
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

function buildEntryAlertPayload(uid, overrides = {}) {
  const ts = new Date(Date.now() - 2000);
  return {
    audience: "ALL_USERS",
    createdByUid: uid,
    createdByName: "Alice Trader",
    pair: "XAUUSD",
    timeframe: "M15",
    bias: "BULLISH",
    confidence: 88,
    entryZone: "2658.00",
    stopLoss: "2650.00",
    tp1: "2674.00",
    tp2: "2686.00",
    riskReward: "1:2.5",
    summary: "Demand Order Block + London Killzone liquidity sweep.",
    source: "AI_VISION",
    createdAt: ts,
    ...overrides,
  };
}

test("Unauthenticated users are denied across all collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).set(buildUserProfilePayload(ALICE_UID)));
  await assertFails(unauthDb.collection("entry_alerts").where("audience", "==", "ALL_USERS").get());
  await assertFails(unauthDb.collection("entry_alerts").doc("alert_1").set(buildEntryAlertPayload(ALICE_UID)));
});

test("User profile creation, usage updates, one-time VIP trial, and cross-user isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();

  // Cannot self-assign VIP at creation
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).set(buildUserProfilePayload(ALICE_UID, { tier: "VIP" })));

  // Valid FREE profile creation succeeds
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).set(buildUserProfilePayload(ALICE_UID)));

  // Daily usage update succeeds while tier remains FREE
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      dailyAnalysisCount: 1,
      lastAnalysisDate: "2026-11-27",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // One-time VIP trial activation succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      tier: "VIP",
      trialActivated: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Cross-user read/write & non-admin user listing fail
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).update({ displayName: "Hacked" }));
});

test("Journal entries: owner CRUD and cross-user isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("journal_entries").doc("j_1").set(buildJournalPayload(ALICE_UID))
  );

  // Reject `@DocumentId` id field inside document body
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("journal_entries").doc("j_2").set(buildJournalPayload(ALICE_UID, { id: "j_2" }))
  );

  // Owner list & partial outcome update succeed
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("journal_entries").get());
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("journal_entries").doc("j_1").update({
      status: "WIN",
      rMultipleResult: 2.8,
      notes: "Clean TP1 and TP2 hit during NY open",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Immutable createdAt tamper fails
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("journal_entries").doc("j_1").update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Cross-user access fails
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("journal_entries").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("journal_entries").doc("j_1").delete());
});

test("Shared entry alerts: any authenticated user can broadcast & all users can subscribe with audience filter", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(
    aliceDb.collection("entry_alerts").doc("alert_1").set(buildEntryAlertPayload(ALICE_UID))
  );

  // Non-admin cannot forge ADMIN_BROADCAST source
  await assertFails(
    aliceDb.collection("entry_alerts").doc("alert_fake_admin").set(
      buildEntryAlertPayload(ALICE_UID, { source: "ADMIN_BROADCAST" })
    )
  );

  // Bob receives Alice's broadcast via filtered query matching allow list
  await assertSucceeds(bobDb.collection("entry_alerts").where("audience", "==", "ALL_USERS").get());

  // Unfiltered query on shared collection fails
  await assertFails(bobDb.collection("entry_alerts").get());

  // Bob cannot delete Alice's alert
  await assertFails(bobDb.collection("entry_alerts").doc("alert_1").delete());
});

test("Admin & Promo Code security: email spoofing blocked, verified admin manages promo & tiers", async () => {
  const spoofAdminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: "boazchapile2004@gmail.com",
    email_verified: false,
  }).firestore();
  const realAdminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: "Boazchapile2004@gmail.com",
    email_verified: true,
  }).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();

  const ts = new Date(Date.now() - 2000);
  const promoPayload = {
    code: "FXVIP2026",
    active: true,
    description: "Launch VIP Pass",
    createdByUid: ADMIN_UID,
    createdAt: ts,
    updatedAt: ts,
  };

  // Unverified email spoof fails
  await assertFails(spoofAdminDb.collection("promo_codes").doc("FXVIP2026").set(promoPayload));

  // Verified admin creates promo code and broadcasts official alert
  await assertSucceeds(realAdminDb.collection("promo_codes").doc("FXVIP2026").set(promoPayload));
  await assertSucceeds(
    realAdminDb.collection("entry_alerts").doc("admin_alert_1").set(
      buildEntryAlertPayload(ADMIN_UID, { source: "ADMIN_BROADCAST" })
    )
  );

  // Alice creates FREE profile and redeems promo code FXVIP2026
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).set(buildUserProfilePayload(ALICE_UID)));
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      tier: "VIP",
      redeemedPromoCode: "FXVIP2026",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Non-admin cannot list promo codes
  await assertFails(aliceDb.collection("promo_codes").get());
});
