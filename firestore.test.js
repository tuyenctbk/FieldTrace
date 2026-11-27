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

function validQuotaPayload(uid, overrides = {}) {
  const past = new Date(Date.now() - 2000);
  return {
    userId: uid,
    dateIso: "2026-11-26",
    emfScansUsed: 1,
    aiAnalysisUsed: 0,
    mappingUsed: 0,
    bonusGraceCredits: 0,
    graceClaimed: false,
    ecoLiteMode: false,
    fallbackCascadeCount: 0,
    createdAt: past,
    updatedAt: past,
    ...overrides,
  };
}

function validSessionPayload(uid, overrides = {}) {
  const past = new Date(Date.now() - 2000);
  return {
    id: 1,
    userId: uid,
    name: "Substation Corridor Scan",
    timestamp: Date.now() - 5000,
    maxEmf: 142.5,
    avgEmf: 58.2,
    notes: "High reading near transformer box",
    pointsCount: 24,
    createdAt: past,
    updatedAt: past,
    ...overrides,
  };
}

function validPointPayload(uid, overrides = {}) {
  const past = new Date(Date.now() - 2000);
  return {
    id: 101,
    userId: uid,
    sessionId: 1,
    timestamp: Date.now() - 4000,
    emfMagnitude: 85.3,
    emfX: 41.2,
    emfY: -53.4,
    emfZ: 52.1,
    latitude: 37.421999,
    longitude: -122.084057,
    photoPath: null,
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

// =========================================================================
// UsageQuota Rules Tests
// =========================================================================

test("UsageQuota: owner can create, read, update, rollover, and delete daily quota ledger", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const quotaRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("usageQuota")
    .doc("daily");

  await assertSucceeds(quotaRef.set(validQuotaPayload(ALICE_UID)));
  await assertSucceeds(quotaRef.get());

  // Increment counters and claim grace credits (userId and createdAt untouched)
  await assertSucceeds(
    quotaRef.update({
      emfScansUsed: 4,
      aiAnalysisUsed: 2,
      mappingUsed: 1,
      bonusGraceCredits: 3,
      graceClaimed: true,
      ecoLiteMode: true,
      fallbackCascadeCount: 1,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Automatic daily rollover reset
  await assertSucceeds(
    quotaRef.update({
      dateIso: "2026-11-27",
      emfScansUsed: 0,
      aiAnalysisUsed: 0,
      mappingUsed: 0,
      bonusGraceCredits: 0,
      graceClaimed: false,
      fallbackCascadeCount: 0,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertSucceeds(quotaRef.delete());
});

test("UsageQuota: unauthenticated user is denied read and write", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const quotaRef = unauthDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("usageQuota")
    .doc("daily");

  await assertFails(quotaRef.get());
  await assertFails(quotaRef.set(validQuotaPayload(ALICE_UID)));
});

test("UsageQuota: cross-user access is denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("usageQuota")
      .doc("daily")
      .set(validQuotaPayload(ALICE_UID))
  );

  const bobRef = bobDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("usageQuota")
    .doc("daily");
  await assertFails(bobRef.get());
  await assertFails(
    bobRef.update({ aiAnalysisUsed: 0, updatedAt: new Date(Date.now() - 1000) })
  );
  await assertFails(bobRef.delete());
});

test("UsageQuota: rejects invalid periodId, ghost fields, future timestamps, and immutable createdAt mutation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const badPeriodRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("usageQuota")
    .doc("yearly");
  await assertFails(badPeriodRef.set(validQuotaPayload(ALICE_UID)));

  const quotaRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("usageQuota")
    .doc("daily");

  // Ghost field injection
  await assertFails(
    quotaRef.set(validQuotaPayload(ALICE_UID, { isAdmin: true }))
  );

  // Negative counter
  await assertFails(
    quotaRef.set(validQuotaPayload(ALICE_UID, { aiAnalysisUsed: -1 }))
  );

  // Future timestamp
  await assertFails(
    quotaRef.set(
      validQuotaPayload(ALICE_UID, {
        createdAt: new Date(Date.now() + 60000),
      })
    )
  );

  // Valid create, then attempt to mutate immutable createdAt
  await assertSucceeds(quotaRef.set(validQuotaPayload(ALICE_UID)));
  await assertFails(
    quotaRef.update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

// =========================================================================
// TraceSession & TracePoint Rules Tests
// =========================================================================

test("TraceSession & TracePoint: owner can create, update, list, and delete sessions and points", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const sessionRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("sessions")
    .doc("1");
  const pointRef = sessionRef.collection("points").doc("101");

  await assertSucceeds(sessionRef.set(validSessionPayload(ALICE_UID)));
  await assertSucceeds(
    sessionRef.update({
      maxEmf: 180.0,
      pointsCount: 25,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("sessions").get()
  );

  await assertSucceeds(pointRef.set(validPointPayload(ALICE_UID)));
  await assertSucceeds(
    pointRef.update({
      emfMagnitude: 92.4,
      photoPath: "/data/user/0/com.soloprono.fieldtrace/files/img_1.jpg",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertSucceeds(sessionRef.collection("points").get());

  await assertSucceeds(pointRef.delete());
  await assertSucceeds(sessionRef.delete());
});

test("TraceSession & TracePoint: cross-user and schema abuse rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  const aliceSessionRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("sessions")
    .doc("1");
  await assertSucceeds(aliceSessionRef.set(validSessionPayload(ALICE_UID)));

  // Cross-user read/write denied
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("sessions").doc("1").get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("sessions")
      .doc("1")
      .collection("points")
      .doc("101")
      .set(validPointPayload(BOB_UID))
  );

  // Oversized name rejected
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("sessions")
      .doc("2")
      .set(validSessionPayload(ALICE_UID, { id: 2, name: "x".repeat(201) }))
  );

  // Out-of-bounds latitude rejected
  await assertFails(
    aliceSessionRef
      .collection("points")
      .doc("102")
      .set(validPointPayload(ALICE_UID, { id: 102, latitude: 120.0 }))
  );
});
