const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "pilot_alice_01";
const BOB_UID = "pilot_bob_02";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validProfile(uid, ts) {
  return {
    userId: uid,
    callsign: "NovaPilot",
    bestScore: 0,
    bestSector: 1,
    bestCombo: 0,
    stardust: 50,
    totalRuns: 0,
    equippedSkinId: "nova_dart",
    unlockedSkinIds: ["nova_dart"],
    createdAt: ts,
    updatedAt: ts,
  };
}

function validRun(uid, ts) {
  return {
    userId: uid,
    score: 2450,
    sector: 3,
    maxCombo: 7,
    stardustEarned: 38,
    skinId: "nova_dart",
    durationSec: 64,
    createdAt: ts,
  };
}

function validLeaderboard(uid, ts) {
  return {
    userId: uid,
    callsign: "NovaPilot",
    bestScore: 2450,
    bestSector: 3,
    bestCombo: 7,
    skinId: "nova_dart",
    visibility: "public",
    createdAt: ts,
    updatedAt: ts,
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

test("Unauthenticated users are denied on profiles, runs, and leaderboard", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const past = new Date(Date.now() - 2000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID, past)));
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("runs").get());
  await assertFails(unauthDb.collection("leaderboard").where("visibility", "==", "public").get());
  await assertFails(unauthDb.collection("leaderboard").doc(ALICE_UID).set(validLeaderboard(ALICE_UID, past)));
});

test("Pilot profile: owner create, RecordRun update, HangarUpdate, and strict anti-tamper checks", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  // Create valid profile (matches Kotlin create map without @DocumentId id)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID, created))
  );

  // Read own profile succeeds
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).get());

  // RecordRun partial update succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      bestScore: 4200,
      bestSector: 4,
      bestCombo: 9,
      stardust: 140,
      totalRuns: 1,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // HangarUpdate partial update succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      stardust: 40,
      equippedSkinId: "solar_flare",
      unlockedSkinIds: ["nova_dart", "solar_flare"],
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject equipping a skin not in unlockedSkinIds
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      equippedSkinId: "aether_crown",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject ghost field / shadow update
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject mutating immutable createdAt
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject tampered future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      callsign: "FuturePilot",
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Reject writing @DocumentId 'id' into document payload
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).set({
      ...validProfile(ALICE_UID, created),
      id: ALICE_UID,
    })
  );
});

test("Cross-user isolation: Bob cannot read or write Alice's profile or runs", async () => {
  const created = new Date(Date.now() - 10000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID, created));
    await db.collection("users").doc(ALICE_UID).collection("runs").doc("run_01").set(validRun(ALICE_UID, created));
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).update({ stardust: 999999, updatedAt: new Date(Date.now() - 500) }));
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("runs").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("runs").doc("run_01").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("runs").doc("run_02").set(validRun(BOB_UID, created)));
});

test("Run history subcollection: owner create & list succeed, updates denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 2000);

  // Empty subcollection list succeeds (no existing() inspection in allow list)
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("runs").get());

  // Create valid run record
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("runs").doc("run_01").set(validRun(ALICE_UID, created))
  );

  // List own runs succeeds
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("runs").get());

  // Updates to immutable runs are denied
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("runs").doc("run_01").update({ score: 999999 })
  );
});

test("Leaderboard: owner writes, filtered public query succeeds, unfiltered query and cross-user writes fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);

  // Alice creates her own leaderboard entry
  await assertSucceeds(
    aliceDb.collection("leaderboard").doc(ALICE_UID).set(validLeaderboard(ALICE_UID, created))
  );

  // Alice updates her own leaderboard entry
  await assertSucceeds(
    aliceDb.collection("leaderboard").doc(ALICE_UID).update({
      callsign: "NovaAce",
      bestScore: 5100,
      bestSector: 5,
      bestCombo: 12,
      skinId: "solar_flare",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Bob can read leaderboard using the visibility == 'public' query filter
  await assertSucceeds(
    bobDb.collection("leaderboard").where("visibility", "==", "public").limit(30).get()
  );

  // Unfiltered leaderboard list query fails (Rules are not filters)
  await assertFails(bobDb.collection("leaderboard").get());

  // Bob cannot overwrite Alice's leaderboard entry
  await assertFails(
    bobDb.collection("leaderboard").doc(ALICE_UID).update({
      bestScore: 1,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});
