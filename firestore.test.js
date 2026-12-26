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

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function nowPast() {
  return new Date(Date.now() - 1000);
}

function nowFuture() {
  return new Date(Date.now() + 60000);
}

function makeScanPayload(uid, overrides = {}) {
  const ts = nowPast();
  return {
    userId: uid,
    denomination: 200,
    genuine: true,
    confidence: 0.96,
    serialNumber: "AB1234567",
    latitude: 9.032,
    longitude: 38.742,
    locationName: "Addis Ababa",
    defectsSummary: "",
    notes: "Clear watermark and thread",
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

function makeIncidentPayload(uid, overrides = {}) {
  const ts = nowPast();
  return {
    userId: uid,
    denomination: 100,
    serialNumber: "XY9876543",
    riskLevel: "HIGH",
    subCity: "Bole",
    latitude: 8.997,
    longitude: 38.786,
    notes: "Suspect note received at market",
    anonymous: true,
    dispatched: true,
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

function makeAlertPayload(uid, overrides = {}) {
  const ts = nowPast();
  return {
    userId: uid,
    visibility: "COMMUNITY",
    denomination: 100,
    serialNumber: "XY9876543",
    subCity: "Bole",
    riskLevel: "HIGH",
    latitude: 8.997,
    longitude: 38.786,
    createdAt: ts,
    updatedAt: ts,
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

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  const ts = nowPast();

  await assertFails(unauth.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauth.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Anon",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    unauth.collection("users").doc(ALICE_UID).collection("scans").get()
  );
  await assertFails(
    unauth
      .collection("users")
      .doc(ALICE_UID)
      .collection("scans")
      .doc("scan_1_200_g")
      .set(makeScanPayload(ALICE_UID))
  );
  await assertFails(
    unauth
      .collection("incident_reports")
      .where("userId", "==", ALICE_UID)
      .get()
  );
  await assertFails(
    unauth
      .collection("shared_alerts")
      .where("visibility", "==", "COMMUNITY")
      .get()
  );
});

test("User profile lifecycle: owner create, get, displayName update, delete; blocks cross-user & shadow fields", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(alice.collection("users").doc(ALICE_UID).get());
  await assertFails(alice.collection("users").get());
  await assertFails(bob.collection("users").doc(ALICE_UID).get());

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).update({
      displayName: "Alice Verified",
      updatedAt: nowPast(),
    })
  );

  // Immutable createdAt cannot change
  await assertFails(
    alice.collection("users").doc(ALICE_UID).update({
      createdAt: nowPast(),
      updatedAt: nowPast(),
    })
  );

  // Shadow field rejected
  await assertFails(
    alice.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: nowPast(),
    })
  );

  // Future timestamp rejected
  await assertFails(
    bob.collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      displayName: "Bob",
      createdAt: nowFuture(),
      updatedAt: nowFuture(),
    })
  );

  await assertSucceeds(alice.collection("users").doc(ALICE_UID).delete());
});

test("Scans subcollection: owner CRUD/list matches Kotlin query; blocks cross-user & invalid payloads", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();

  // Empty subcollection list query succeeds
  await assertSucceeds(
    alice
      .collection("users")
      .doc(ALICE_UID)
      .collection("scans")
      .orderBy("createdAt", "desc")
      .get()
  );

  // Valid scan without optional localPhotoPath
  await assertSucceeds(
    alice
      .collection("users")
      .doc(ALICE_UID)
      .collection("scans")
      .doc("scan_1735020000000_200_g")
      .set(makeScanPayload(ALICE_UID))
  );

  // Valid scan with optional localPhotoPath
  await assertSucceeds(
    alice
      .collection("users")
      .doc(ALICE_UID)
      .collection("scans")
      .doc("scan_1735020000001_100_c")
      .set(
        makeScanPayload(ALICE_UID, {
          denomination: 100,
          genuine: false,
          localPhotoPath: "/data/user/0/com.example/files/scan.jpg",
        })
      )
  );

  // Null localPhotoPath rejected (Kotlin strips nulls)
  await assertFails(
    alice
      .collection("users")
      .doc(ALICE_UID)
      .collection("scans")
      .doc("scan_1735020000002_100_c")
      .set(makeScanPayload(ALICE_UID, { localPhotoPath: null }))
  );

  // Spoofed userId, invalid denomination, out-of-range confidence, ghost field rejected
  await assertFails(
    alice
      .collection("users")
      .doc(ALICE_UID)
      .collection("scans")
      .doc("scan_spoof")
      .set(makeScanPayload(BOB_UID))
  );
  await assertFails(
    alice
      .collection("users")
      .doc(ALICE_UID)
      .collection("scans")
      .doc("scan_bad_denom")
      .set(makeScanPayload(ALICE_UID, { denomination: 999 }))
  );
  await assertFails(
    alice
      .collection("users")
      .doc(ALICE_UID)
      .collection("scans")
      .doc("scan_bad_conf")
      .set(makeScanPayload(ALICE_UID, { confidence: 1.5 }))
  );
  await assertFails(
    alice
      .collection("users")
      .doc(ALICE_UID)
      .collection("scans")
      .doc("scan_extra")
      .set(makeScanPayload(ALICE_UID, { extra: "nope" }))
  );

  // Cross-user read/write/delete denied
  await assertFails(
    bob.collection("users").doc(ALICE_UID).collection("scans").get()
  );
  await assertFails(
    bob
      .collection("users")
      .doc(ALICE_UID)
      .collection("scans")
      .doc("scan_1735020000000_200_g")
      .delete()
  );

  // Updates are disallowed (scans are immutable)
  await assertFails(
    alice
      .collection("users")
      .doc(ALICE_UID)
      .collection("scans")
      .doc("scan_1735020000000_200_g")
      .update({ notes: "tampered" })
  );

  // Owner list & delete succeed
  await assertSucceeds(
    alice
      .collection("users")
      .doc(ALICE_UID)
      .collection("scans")
      .orderBy("createdAt", "desc")
      .get()
  );
  await assertSucceeds(
    alice
      .collection("users")
      .doc(ALICE_UID)
      .collection("scans")
      .doc("scan_1735020000000_200_g")
      .delete()
  );
});

test("Incident reports & shared alerts batch create, queries, isolation, and delete", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();

  const reportRef = alice.collection("incident_reports").doc("rpt_123_abc");
  const alertRef = alice.collection("shared_alerts").doc("alt_123_abc");

  const batch = alice.batch();
  batch.set(reportRef, makeIncidentPayload(ALICE_UID));
  batch.set(alertRef, makeAlertPayload(ALICE_UID));
  await assertSucceeds(batch.commit());

  // Filtered owner query succeeds; unfiltered query fails
  await assertSucceeds(
    alice.collection("incident_reports").where("userId", "==", ALICE_UID).get()
  );
  await assertFails(alice.collection("incident_reports").get());

  // Cross-user incident report read/delete fails
  await assertFails(bob.collection("incident_reports").doc("rpt_123_abc").get());
  await assertFails(
    bob.collection("incident_reports").where("userId", "==", ALICE_UID).get()
  );
  await assertFails(
    bob.collection("incident_reports").doc("rpt_123_abc").delete()
  );

  // Community alert query succeeds for both Alice and Bob; unfiltered fails
  await assertSucceeds(
    bob.collection("shared_alerts").where("visibility", "==", "COMMUNITY").get()
  );
  await assertSucceeds(
    alice
      .collection("shared_alerts")
      .where("visibility", "==", "COMMUNITY")
      .where("userId", "==", ALICE_UID)
      .get()
  );
  await assertFails(bob.collection("shared_alerts").get());

  // Non-author cannot delete alert; invalid visibility rejected
  await assertFails(bob.collection("shared_alerts").doc("alt_123_abc").delete());
  await assertFails(
    bob
      .collection("shared_alerts")
      .doc("alt_bad")
      .set(makeAlertPayload(BOB_UID, { visibility: "PRIVATE" }))
  );

  // Author can delete both report and alert
  await assertSucceeds(reportRef.delete());
  await assertSucceeds(alertRef.delete());
});
