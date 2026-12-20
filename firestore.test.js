const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_user_123";
const BOB_UID = "bob_user_456";
const MALLORY_UID = "mallory_user_789";
const VALID_CODE = "ABCD2345";
const REVOKED_CODE = "WXYZ6789";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validProfile(uid, ts) {
  return {
    userId: uid,
    displayName: "Alice Sharma",
    email: "alice@example.com",
    phoneNumber: "+919876543210",
    shareAccuracy: true,
    historyEnabled: false,
    defaultMapMode: "DEFAULT",
    defaultExpiryMinutes: 60,
    notificationsEnabled: true,
    createdAt: ts,
    updatedAt: ts,
  };
}

function validShareCode(ownerUid, code, ts, expiresAtEpochMs, status = "ACTIVE") {
  return {
    ownerUid,
    ownerName: "Alice Sharma",
    code,
    status,
    expiresAtEpochMs,
    shareAccuracy: true,
    latitude: 28.6139,
    longitude: 77.2090,
    accuracyMeters: 12.5,
    locationLabel: "New Delhi",
    lastLocationAt: ts,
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

test("Unauthenticated users are denied all reads and writes", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  const ts = new Date(Date.now() - 2000);
  await assertFails(db.collection("users").doc(ALICE_UID).get());
  await assertFails(db.collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID, ts)));
  await assertFails(db.collection("shareCodes").doc(VALID_CODE).get());
  await assertFails(db.collection("shareCodes").get());
  await assertFails(db.collection("users").get());
});

test("Users can manage only their own profile and cannot list users", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 5000);

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID, ts)));
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).get());

  // Partial update allowed, immutable createdAt preserved
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Alice S.",
      defaultMapMode: "SATELLITE",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject ghost field / shadow update
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject invalid map mode & future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      defaultMapMode: "INVALID_LAYER",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Bad Time",
      updatedAt: new Date(Date.now() + 120000),
    })
  );

  // Reject immutable createdAt mutation
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // PII isolation: Bob cannot read or write Alice's profile
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).update({ displayName: "Hacked" }));

  // Enumeration forbidden
  await assertFails(aliceDb.collection("users").get());
  await assertFails(bobDb.collection("users").get());
});

test("Friends subcollection enforces owner-only isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 3000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("friends").doc(BOB_UID).set({
      userId: ALICE_UID,
      friendUid: BOB_UID,
      friendName: "Bob Kumar",
      shareCode: VALID_CODE,
      addedAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("friends").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("friends").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("friends").doc(BOB_UID).delete());

  // Reject invalid shareCode format
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("friends").doc(MALLORY_UID).set({
      userId: ALICE_UID,
      friendUid: MALLORY_UID,
      friendName: "Mallory",
      shareCode: "bad!",
      addedAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("friends").doc(BOB_UID).delete());
});

test("Location history subcollection enforces owner-only immutable records", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 2000);

  const recRef = aliceDb.collection("users").doc(ALICE_UID).collection("locationHistory").doc("hist_1");
  await assertSucceeds(
    recRef.set({
      userId: ALICE_UID,
      latitude: 19.0760,
      longitude: 72.8777,
      accuracyMeters: 15.0,
      placeLabel: "Mumbai",
      note: "Marine Drive",
      savedAt: ts,
    })
  );

  // Coordinate bounds enforced
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("locationHistory").doc("hist_bad").set({
      userId: ALICE_UID,
      latitude: 999,
      longitude: 72.8777,
      accuracyMeters: 15.0,
      placeLabel: "Invalid",
      savedAt: ts,
    })
  );

  // Immutable: updates forbidden
  await assertFails(recRef.update({ placeLabel: "Edited" }));
  // Cross-user blocked
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("locationHistory").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("locationHistory").doc("hist_1").delete());

  // Owner can list & delete
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("locationHistory").get());
  await assertSucceeds(recRef.delete());
});

test("Share codes allow exact-code read only while ACTIVE & unexpired; terminal revocation enforced", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 5000);
  const futureExpiry = Date.now() + 60 * 60 * 1000;
  const pastExpiry = Date.now() - 10 * 1000;

  // Owner creates active share code
  await assertSucceeds(
    aliceDb.collection("shareCodes").doc(VALID_CODE).set(
      validShareCode(ALICE_UID, VALID_CODE, ts, futureExpiry, "ACTIVE")
    )
  );

  // Bob can get exact active code, CANNOT list all codes
  await assertSucceeds(bobDb.collection("shareCodes").doc(VALID_CODE).get());
  await assertFails(bobDb.collection("shareCodes").get());
  await assertFails(bobDb.collection("shareCodes").where("ownerUid", "==", ALICE_UID).get());

  // Owner can list own share codes
  await assertSucceeds(aliceDb.collection("shareCodes").where("ownerUid", "==", ALICE_UID).get());

  // Bob cannot hijack or update Alice's location
  await assertFails(
    bobDb.collection("shareCodes").doc(VALID_CODE).update({
      latitude: 1.0,
      longitude: 1.0,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Alice updates live location
  await assertSucceeds(
    aliceDb.collection("shareCodes").doc(VALID_CODE).update({
      latitude: 28.6200,
      longitude: 77.2100,
      accuracyMeters: 8.0,
      locationLabel: "Connaught Place",
      lastLocationAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Alice revokes immediately (terminal)
  await assertSucceeds(
    aliceDb.collection("shareCodes").doc(VALID_CODE).update({
      status: "REVOKED",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Bob immediately loses read access
  await assertFails(bobDb.collection("shareCodes").doc(VALID_CODE).get());

  // Alice cannot un-revoke a terminal REVOKED code
  await assertFails(
    aliceDb.collection("shareCodes").doc(VALID_CODE).update({
      status: "ACTIVE",
      updatedAt: new Date(Date.now() - 100),
    })
  );

  // Expired code blocks non-owner reads immediately
  await assertSucceeds(
    aliceDb.collection("shareCodes").doc(REVOKED_CODE).set(
      validShareCode(ALICE_UID, REVOKED_CODE, ts, pastExpiry, "ACTIVE")
    )
  );
  await assertFails(bobDb.collection("shareCodes").doc(REVOKED_CODE).get());
  await assertSucceeds(aliceDb.collection("shareCodes").doc(REVOKED_CODE).get());
});
