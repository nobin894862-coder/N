const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function sampleRecord(uid, overrides = {}) {
  const past = new Date(Date.now() - 5000);
  return {
    userId: uid,
    brokerName: "Quotex",
    marketId: "EURUSD_OTC",
    marketSymbol: "EUR/USD OTC",
    timeframeCode: "M1",
    direction: "CALL_BUY",
    accuracyPct: 78,
    entryPrice: 1.08452,
    stopLoss: 1.08402,
    takeProfit: 1.08502,
    openedAtMs: 1700000000000,
    expiresAtMs: 1700000060000,
    status: "PENDING",
    geminiAligned: true,
    noteBn: "Multi-TF + AI কনফার্মেশন",
    decimals: 5,
    createdAt: past,
    updatedAt: past,
    ...overrides,
  };
}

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

test("Unauthenticated user cannot read or write journal", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("journal").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("journal")
      .doc("rec_1")
      .set(sampleRecord(ALICE_UID))
  );
});

test("Owner can create, list, partially update outcome, and delete journal record", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const col = aliceDb.collection("users").doc(ALICE_UID).collection("journal");

  await assertSucceeds(col.doc("rec_1").set(sampleRecord(ALICE_UID)));
  await assertSucceeds(col.orderBy("openedAtMs", "desc").get());
  await assertSucceeds(
    col.doc("rec_1").update({
      status: "WIN",
      exitPrice: 1.0851,
      noteBn: "লাইভ চেক: WIN",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertSucceeds(col.doc("rec_1").delete());
});

test("Cross-user isolation blocks Bob from reading or modifying Alice journal", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx
      .firestore()
      .collection("users")
      .doc(ALICE_UID)
      .collection("journal")
      .doc("rec_alice")
      .set(sampleRecord(ALICE_UID));
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const aliceCol = bobDb.collection("users").doc(ALICE_UID).collection("journal");
  await assertFails(aliceCol.doc("rec_alice").get());
  await assertFails(aliceCol.get());
  await assertFails(
    aliceCol.doc("rec_alice").update({
      status: "LOSS",
      noteBn: "Hijacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(aliceCol.doc("rec_alice").delete());
});

test("Rejects @DocumentId key, invalid status, future timestamp, ghost field, and immutable edit", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const col = aliceDb.collection("users").doc(ALICE_UID).collection("journal");

  // Extra @DocumentId 'id' field
  await assertFails(
    col.doc("rec_bad_id").set(sampleRecord(ALICE_UID, { id: "rec_bad_id" }))
  );
  // Ghost field
  await assertFails(
    col.doc("rec_ghost").set(sampleRecord(ALICE_UID, { isAdmin: true }))
  );
  // Invalid status enum
  await assertFails(
    col.doc("rec_enum").set(sampleRecord(ALICE_UID, { status: "INVALID" }))
  );
  // Future timestamp
  await assertFails(
    col.doc("rec_future").set(
      sampleRecord(ALICE_UID, {
        createdAt: new Date(Date.now() + 120000),
        updatedAt: new Date(Date.now() + 120000),
      })
    )
  );
  // Valid create, then immutable createdAt / marketSymbol mutation
  await assertSucceeds(col.doc("rec_ok").set(sampleRecord(ALICE_UID)));
  await assertFails(
    col.doc("rec_ok").update({
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    col.doc("rec_ok").update({
      marketSymbol: "GBP/USD",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});
