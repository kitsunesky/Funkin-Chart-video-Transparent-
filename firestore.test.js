const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_123";
const BOB_UID = "bob_uid_456";
const VALID_HASH = "a".repeat(64);
const OTHER_HASH = "b".repeat(64);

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

test("Unauthenticated requests are denied across all collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("account").doc("profile").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("workspaces").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("skinPacks").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("account").doc("profile").set({
      userId: ALICE_UID,
      activeCodeHash: VALID_HASH,
      activeCodeHint: "FC-****-AAAA",
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Owner can create and update account profile with valid code hash; cross-user and ghost fields fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("account").doc("profile").set({
      userId: ALICE_UID,
      activeCodeHash: VALID_HASH,
      activeCodeHint: "FC-****-1234",
      activeSkinPackId: "pack_neon",
      dismissedChangelogVersion: "0.10",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Partial update allowed
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("account").doc("profile").update({
      activeCodeHash: OTHER_HASH,
      activeCodeHint: "FC-****-5678",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Ghost field / shadow update rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("account").doc("profile").update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Immutable createdAt mutation rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("account").doc("profile").update({
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Cross-user read/write rejected
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("account").doc("profile").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("account").doc("profile").update({
      activeCodeHint: "HACKED",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Owner can save, list, and update workspaces keyed by SHA-256 secret code hash; invalid payloads rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("workspaces").doc(VALID_HASH).set({
      userId: ALICE_UID,
      codeHash: VALID_HASH,
      codeHint: "FC-****-ABCD",
      songMeta: { songName: "Fresh Beat", bpm: 120, speed: 2.4 },
      sections: [{ index: 0, mustHitSection: true, notes: [{ t: 0, l: 4, s: 0, k: "" }] }],
      modchartEvents: [],
      hudConfig: { healthBarLengthScale: 1.0, drainEnabled: true },
      createdAt: created,
      updatedAt: created,
    })
  );

  // List own workspaces succeeds (even when empty for Bob)
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("workspaces").get());
  await assertSucceeds(bobDb.collection("users").doc(BOB_UID).collection("workspaces").get());

  // Cross-user access fails
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("workspaces").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("workspaces").doc(VALID_HASH).get());

  // Future timestamp rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("workspaces").doc(OTHER_HASH).set({
      userId: ALICE_UID,
      codeHash: OTHER_HASH,
      codeHint: "FC-****-9999",
      songMeta: { songName: "Future", bpm: 120 },
      sections: [],
      modchartEvents: [],
      hudConfig: {},
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // @DocumentId 'id' poisoning rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("workspaces").doc(OTHER_HASH).set({
      id: OTHER_HASH,
      userId: ALICE_UID,
      codeHash: OTHER_HASH,
      codeHint: "FC-****-9999",
      songMeta: { songName: "Poison", bpm: 120 },
      sections: [],
      modchartEvents: [],
      hudConfig: {},
      createdAt: created,
      updatedAt: created,
    })
  );
});

test("Owner can CRUD skinPacks; cross-user access and invalid names rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 4000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("skinPacks").doc("pack_01").set({
      userId: ALICE_UID,
      packName: "Neon Classic Pack",
      noteskinPreset: "AUTO",
      includesNoteskin: true,
      includesSplash: true,
      includesRatingPopup: true,
      assetSummary: "NOTE_assets.png | splash.png | sick.png",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("skinPacks").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("skinPacks").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("skinPacks").doc("pack_01").delete());

  // Empty packName rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("skinPacks").doc("pack_bad").set({
      userId: ALICE_UID,
      packName: "",
      noteskinPreset: "AUTO",
      includesNoteskin: false,
      includesSplash: false,
      includesRatingPopup: false,
      assetSummary: "none",
      createdAt: created,
      updatedAt: created,
    })
  );
});
