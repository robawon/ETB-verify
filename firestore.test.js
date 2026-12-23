const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { createRequire } = require("node:module");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

// Resolve FieldValue.serverTimestamp() via @firebase/rules-unit-testing's bundled compat SDK
// so `createdAt == request.time` and `updatedAt == request.time` are tested faithfully.
const rutRequire = createRequire(require.resolve("@firebase/rules-unit-testing"));
const firebaseCompat = rutRequire("firebase/compat/app");
rutRequire("firebase/compat/firestore");
const serverTimestamp = () => firebaseCompat.default.firestore.FieldValue.serverTimestamp();

const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

const BANK_OFFICE_A = "bank_cbe_merkato";
const BANK_OFFICE_B = "bank_awash_bole";
const CITY_OFFICE_A = "city_addis_ababa";
const CITY_OFFICE_B = "city_adama";

const BANK_MGR_A = "bank_mgr_a";
const BANK_STAFF_A = "bank_staff_a";
const BANK_PENDING_A = "bank_pending_a";
const BANK_STAFF_B = "bank_staff_b";
const CITY_MGR_A = "city_mgr_a";
const CITY_STAFF_A = "city_staff_a";
const CITY_STAFF_B = "city_staff_b";
const PUBLIC_ANON = "anon_reporter_1";
const OTHER_PUBLIC = "anon_reporter_2";
const NEW_STAFF_UID = "new_staff_1";

let testEnv;

async function seedFixtures() {
  const past = new Date(Date.now() - 120_000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();

    await db.collection("offices").doc(BANK_OFFICE_A).set({
      name: "CBE Merkato Branch",
      type: "bank",
      city: "Addis Ababa",
      active: true,
      createdAt: past,
    });
    await db.collection("offices").doc(BANK_OFFICE_B).set({
      name: "Awash Bole Branch",
      type: "bank",
      city: "Addis Ababa",
      active: true,
      createdAt: past,
    });
    await db.collection("offices").doc(CITY_OFFICE_A).set({
      name: "Addis Ababa City Admin",
      type: "city_admin",
      city: "Addis Ababa",
      active: true,
      createdAt: past,
    });
    await db.collection("offices").doc(CITY_OFFICE_B).set({
      name: "Adama City Admin",
      type: "city_admin",
      city: "Adama",
      active: true,
      createdAt: past,
    });

    const users = [
      { uid: BANK_MGR_A, email: "bmgr.a@test.et", displayName: "Bank Mgr A", role: "bank", level: "manager", officeId: BANK_OFFICE_A, status: "approved" },
      { uid: BANK_STAFF_A, email: "bstaff.a@test.et", displayName: "Bank Staff A", role: "bank", level: "staff", officeId: BANK_OFFICE_A, status: "approved" },
      { uid: BANK_PENDING_A, email: "bpending.a@test.et", displayName: "Bank Pending A", role: "bank", level: "staff", officeId: BANK_OFFICE_A, status: "pending" },
      { uid: BANK_STAFF_B, email: "bstaff.b@test.et", displayName: "Bank Staff B", role: "bank", level: "staff", officeId: BANK_OFFICE_B, status: "approved" },
      { uid: CITY_MGR_A, email: "cmgr.a@test.et", displayName: "City Mgr A", role: "city_admin", level: "manager", officeId: CITY_OFFICE_A, status: "approved" },
      { uid: CITY_STAFF_A, email: "cstaff.a@test.et", displayName: "City Staff A", role: "city_admin", level: "staff", officeId: CITY_OFFICE_A, status: "approved" },
      { uid: CITY_STAFF_B, email: "cstaff.b@test.et", displayName: "City Staff B", role: "city_admin", level: "staff", officeId: CITY_OFFICE_B, status: "approved" },
    ];
    for (const u of users) {
      await db.collection("users").doc(u.uid).set({
        ...u,
        createdAt: past,
        updatedAt: past,
      });
    }
  });
}

function buildReportPayload(reporterUid, overrides = {}) {
  return {
    reporterUid,
    denomination: 200,
    serialNumber: "AB1234567",
    confidence: 0.94,
    locationText: "Merkato, near Anwar Mosque",
    latitude: 9.0345,
    longitude: 38.736,
    notes: "Missing color-shift ink",
    bankOfficeId: BANK_OFFICE_A,
    cityOfficeId: CITY_OFFICE_A,
    status: "submitted",
    scannedAt: new Date(Date.now() - 5_000),
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
    ...overrides,
  };
}

function submitReportBatch(db, uid, reportId, reportOverrides = {}) {
  const batch = db.batch();
  batch.set(db.collection("reports").doc(reportId), buildReportPayload(uid, reportOverrides));
  batch.set(db.collection("reportRateLimits").doc(uid), {
    lastReportId: reportId,
    lastReportAt: serverTimestamp(),
  });
  return batch.commit();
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
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  await testEnv.clearFirestore();
  await seedFixtures();
});

// --- BASELINE: Offices & Registration ---

test("Public can read active offices without login, but cannot write offices", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertSucceeds(unauth.collection("offices").where("active", "==", true).get());
  await assertSucceeds(unauth.collection("offices").doc(BANK_OFFICE_A).get());
  await assertFails(
    unauth.collection("offices").doc("fake_office").set({
      name: "Fake",
      type: "bank",
      city: "Addis Ababa",
      active: true,
      createdAt: serverTimestamp(),
    })
  );
});

test("New staff registration is forced to pending staff in active matching office", async () => {
  const db = testEnv.authenticatedContext(NEW_STAFF_UID, {
    email: "new@bank.et",
    email_verified: true,
  }).firestore();

  await assertSucceeds(
    db.collection("users").doc(NEW_STAFF_UID).set({
      uid: NEW_STAFF_UID,
      email: "new@bank.et",
      displayName: "New Staff",
      role: "bank",
      level: "staff",
      officeId: BANK_OFFICE_A,
      status: "pending",
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    })
  );

  const db2 = testEnv.authenticatedContext("evil_mgr", {
    email: "evil@bank.et",
    email_verified: true,
  }).firestore();
  await assertFails(
    db2.collection("users").doc("evil_mgr").set({
      uid: "evil_mgr",
      email: "evil@bank.et",
      displayName: "Evil",
      role: "bank",
      level: "manager",
      officeId: BANK_OFFICE_A,
      status: "pending",
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    })
  );
  await assertFails(
    db2.collection("users").doc("evil_mgr").set({
      uid: "evil_mgr",
      email: "evil@bank.et",
      displayName: "Evil",
      role: "bank",
      level: "staff",
      officeId: BANK_OFFICE_A,
      status: "approved",
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    })
  );
  await assertFails(
    db2.collection("users").doc("evil_mgr").set({
      uid: "evil_mgr",
      email: "evil@bank.et",
      displayName: "Evil",
      role: "bank",
      level: "staff",
      officeId: CITY_OFFICE_A,
      status: "pending",
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    })
  );
});

// --- POINT 2: /users read rules ---

test("Point 2: users read own doc; approved manager reads only same-office users", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  const staffA = testEnv.authenticatedContext(BANK_STAFF_A).firestore();
  const mgrA = testEnv.authenticatedContext(BANK_MGR_A).firestore();
  const pendingMgr = testEnv.authenticatedContext(BANK_PENDING_A).firestore();

  await assertFails(unauth.collection("users").doc(BANK_STAFF_A).get());
  await assertSucceeds(staffA.collection("users").doc(BANK_STAFF_A).get());
  await assertFails(staffA.collection("users").doc(BANK_PENDING_A).get());
  await assertFails(
    staffA.collection("users")
      .where("officeId", "==", BANK_OFFICE_A)
      .where("role", "==", "bank")
      .get()
  );

  await assertSucceeds(mgrA.collection("users").doc(BANK_STAFF_A).get());
  await assertSucceeds(mgrA.collection("users").doc(BANK_PENDING_A).get());
  await assertSucceeds(
    mgrA.collection("users")
      .where("officeId", "==", BANK_OFFICE_A)
      .where("role", "==", "bank")
      .get()
  );

  await assertFails(mgrA.collection("users").doc(BANK_STAFF_B).get());
  await assertFails(mgrA.collection("users").doc(CITY_STAFF_A).get());
  await assertFails(mgrA.collection("users").get());
  await assertFails(pendingMgr.collection("users").doc(BANK_STAFF_A).get());
});

// --- Self-update lock & POINT 3: manager approve/reject/disable ---

test("Nobody can change their own role, level, officeId, or status", async () => {
  const staffA = testEnv.authenticatedContext(BANK_STAFF_A).firestore();
  const pendingA = testEnv.authenticatedContext(BANK_PENDING_A).firestore();

  await assertSucceeds(
    staffA.collection("users").doc(BANK_STAFF_A).update({
      displayName: "Updated Name",
      updatedAt: serverTimestamp(),
    })
  );

  await assertFails(staffA.collection("users").doc(BANK_STAFF_A).update({ level: "manager", updatedAt: serverTimestamp() }));
  await assertFails(staffA.collection("users").doc(BANK_STAFF_A).update({ role: "city_admin", updatedAt: serverTimestamp() }));
  await assertFails(staffA.collection("users").doc(BANK_STAFF_A).update({ officeId: BANK_OFFICE_B, updatedAt: serverTimestamp() }));
  await assertFails(pendingA.collection("users").doc(BANK_PENDING_A).update({ status: "approved", updatedAt: serverTimestamp() }));
});

test("Point 3: manager approves pending staff and disables approved staff; disabled loses access", async () => {
  const mgrA = testEnv.authenticatedContext(BANK_MGR_A).firestore();
  const staffA = testEnv.authenticatedContext(BANK_STAFF_A).firestore();

  await assertSucceeds(
    mgrA.collection("users").doc(BANK_PENDING_A).update({
      status: "approved",
      updatedAt: serverTimestamp(),
    })
  );
  await assertSucceeds(
    mgrA.collection("users").doc(BANK_STAFF_A).update({
      status: "disabled",
      updatedAt: serverTimestamp(),
    })
  );

  await assertFails(mgrA.collection("users").doc(BANK_MGR_A).update({ status: "disabled", updatedAt: serverTimestamp() }));
  await assertFails(mgrA.collection("users").doc(BANK_PENDING_A).update({ level: "manager", updatedAt: serverTimestamp() }));
  await assertFails(mgrA.collection("users").doc(BANK_STAFF_B).update({ status: "disabled", updatedAt: serverTimestamp() }));

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("reports").doc("rep_after_disable").set({
      reporterUid: PUBLIC_ANON,
      denomination: 100,
      serialNumber: "ZZ999",
      confidence: 0.9,
      locationText: "Merkato",
      bankOfficeId: BANK_OFFICE_A,
      cityOfficeId: CITY_OFFICE_A,
      status: "submitted",
      scannedAt: new Date(Date.now() - 10_000),
      createdAt: new Date(Date.now() - 10_000),
      updatedAt: new Date(Date.now() - 10_000),
    });
  });
  await assertFails(staffA.collection("reports").doc("rep_after_disable").get());
  await assertFails(
    staffA.collection("reports").doc("rep_after_disable").update({
      status: "bank_verified",
      bankDecision: "counterfeit",
      bankUpdatedByUid: BANK_STAFF_A,
      updatedAt: serverTimestamp(),
    })
  );
});

// --- POINT 4 & POINT 6: Atomic rate limit bound to reportId + createdAt == request.time + scannedAt ---

test("Point 4: report requires matching rate-limit write; batch cannot create 2 reports; 60s cooldown enforced", async () => {
  const anon = testEnv.authenticatedContext(PUBLIC_ANON, {
    firebase: { sign_in_provider: "anonymous" },
  }).firestore();

  await assertFails(anon.collection("reports").doc("r_no_rl").set(buildReportPayload(PUBLIC_ANON)));

  const badBatch = anon.batch();
  badBatch.set(anon.collection("reports").doc("r_mismatch"), buildReportPayload(PUBLIC_ANON));
  badBatch.set(anon.collection("reportRateLimits").doc(PUBLIC_ANON), {
    lastReportId: "other_id",
    lastReportAt: serverTimestamp(),
  });
  await assertFails(badBatch.commit());

  const doubleBatch = anon.batch();
  doubleBatch.set(anon.collection("reports").doc("r_one"), buildReportPayload(PUBLIC_ANON));
  doubleBatch.set(anon.collection("reports").doc("r_two"), buildReportPayload(PUBLIC_ANON));
  doubleBatch.set(anon.collection("reportRateLimits").doc(PUBLIC_ANON), {
    lastReportId: "r_one",
    lastReportAt: serverTimestamp(),
  });
  await assertFails(doubleBatch.commit());

  await assertSucceeds(submitReportBatch(anon, PUBLIC_ANON, "r_valid_1"));
  await assertFails(submitReportBatch(anon, PUBLIC_ANON, "r_too_soon"));

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("reportRateLimits").doc(PUBLIC_ANON).set({
      lastReportId: "r_valid_1",
      lastReportAt: new Date(Date.now() - 61_000),
    });
  });
  await assertSucceeds(submitReportBatch(anon, PUBLIC_ANON, "r_after_cooldown"));
});

test("Point 6: createdAt must equal request.time and scannedAt must be <= request.time", async () => {
  const anon = testEnv.authenticatedContext(PUBLIC_ANON).firestore();

  await assertFails(
    submitReportBatch(anon, PUBLIC_ANON, "r_past_created", {
      createdAt: new Date(Date.now() - 5_000),
    })
  );
  await assertFails(
    submitReportBatch(anon, PUBLIC_ANON, "r_future_created", {
      createdAt: new Date(Date.now() + 60_000),
    })
  );
  await assertFails(
    submitReportBatch(anon, PUBLIC_ANON, "r_future_scanned", {
      scannedAt: new Date(Date.now() + 60_000),
    })
  );
  await assertSucceeds(
    submitReportBatch(anon, PUBLIC_ANON, "r_valid_ts", {
      scannedAt: new Date(Date.now() - 3_600_000),
    })
  );
});

// --- POINT 5: Status workflow + strict field allowlists ---

test("Point 5: bank & city status workflow and strict field allowlists", async () => {
  const anon = testEnv.authenticatedContext(PUBLIC_ANON).firestore();
  const otherAnon = testEnv.authenticatedContext(OTHER_PUBLIC).firestore();
  const bankA = testEnv.authenticatedContext(BANK_STAFF_A).firestore();
  const bankB = testEnv.authenticatedContext(BANK_STAFF_B).firestore();
  const cityA = testEnv.authenticatedContext(CITY_STAFF_A).firestore();
  const cityB = testEnv.authenticatedContext(CITY_STAFF_B).firestore();

  await assertSucceeds(submitReportBatch(anon, PUBLIC_ANON, "rep_fake"));

  await assertSucceeds(anon.collection("reports").doc("rep_fake").get());
  await assertFails(otherAnon.collection("reports").doc("rep_fake").get());
  await assertFails(bankB.collection("reports").doc("rep_fake").get());
  await assertFails(cityB.collection("reports").doc("rep_fake").get());

  await assertFails(
    cityA.collection("reports").doc("rep_fake").update({
      status: "investigating",
      cityUpdatedByUid: CITY_STAFF_A,
      updatedAt: serverTimestamp(),
    })
  );
  await assertFails(
    bankA.collection("reports").doc("rep_fake").update({
      status: "bank_verified",
      bankDecision: "counterfeit",
      bankUpdatedByUid: BANK_STAFF_A,
      serialNumber: "TAMPERED",
      updatedAt: serverTimestamp(),
    })
  );
  await assertFails(
    bankA.collection("reports").doc("rep_fake").update({
      status: "bank_verified",
      bankDecision: "counterfeit",
      bankUpdatedByUid: BANK_STAFF_A,
      cityNotes: "Spoofed",
      updatedAt: serverTimestamp(),
    })
  );

  await assertSucceeds(
    bankA.collection("reports").doc("rep_fake").update({
      status: "bank_verified",
      bankDecision: "counterfeit",
      bankNotes: "Confirmed missing watermark",
      bankUpdatedByUid: BANK_STAFF_A,
      updatedAt: serverTimestamp(),
    })
  );

  await assertFails(
    cityA.collection("reports").doc("rep_fake").update({
      status: "investigating",
      cityUpdatedByUid: CITY_STAFF_A,
      bankNotes: "Overwritten",
      updatedAt: serverTimestamp(),
    })
  );
  await assertFails(
    cityA.collection("reports").doc("rep_fake").update({
      status: "investigating",
      cityUpdatedByUid: CITY_STAFF_A,
      locationText: "Changed",
      updatedAt: serverTimestamp(),
    })
  );

  await assertSucceeds(
    cityA.collection("reports").doc("rep_fake").update({
      status: "investigating",
      cityNotes: "Assigned to Merkato unit",
      cityUpdatedByUid: CITY_STAFF_A,
      updatedAt: serverTimestamp(),
    })
  );
  await assertSucceeds(
    cityA.collection("reports").doc("rep_fake").update({
      status: "closed",
      cityNotes: "Case resolved",
      cityUpdatedByUid: CITY_STAFF_A,
      updatedAt: serverTimestamp(),
    })
  );

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("reportRateLimits").doc(PUBLIC_ANON).set({
      lastReportId: "rep_fake",
      lastReportAt: new Date(Date.now() - 61_000),
    });
  });
  await assertSucceeds(submitReportBatch(anon, PUBLIC_ANON, "rep_genuine"));
  await assertSucceeds(
    bankA.collection("reports").doc("rep_genuine").update({
      status: "closed",
      bankDecision: "genuine",
      bankNotes: "Verified authentic at branch",
      bankUpdatedByUid: BANK_STAFF_A,
      updatedAt: serverTimestamp(),
    })
  );
  await assertFails(
    cityA.collection("reports").doc("rep_genuine").update({
      status: "investigating",
      cityUpdatedByUid: CITY_STAFF_A,
      updatedAt: serverTimestamp(),
    })
  );
});

// --- POINT 7: Offline queued report retry parity ---

test("Point 7: queued offline report (older scannedAt) uploads on retry with matching rate-limit batch", async () => {
  const anon = testEnv.authenticatedContext(PUBLIC_ANON).firestore();
  const scannedHoursAgo = new Date(Date.now() - 4 * 3_600_000);

  const batch = anon.batch();
  batch.set(anon.collection("reports").doc("offline_uuid_1"), {
    reporterUid: PUBLIC_ANON,
    denomination: 100,
    serialNumber: "OFF778899",
    confidence: 0.89,
    locationText: "Piassa, near Cinema Empire",
    bankOfficeId: BANK_OFFICE_A,
    cityOfficeId: CITY_OFFICE_A,
    status: "submitted",
    scannedAt: scannedHoursAgo,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  });
  batch.set(anon.collection("reportRateLimits").doc(PUBLIC_ANON), {
    lastReportId: "offline_uuid_1",
    lastReportAt: serverTimestamp(),
  });
  await assertSucceeds(batch.commit());

  await assertFails(
    submitReportBatch(anon, PUBLIC_ANON, "offline_uuid_1", {
      scannedAt: scannedHoursAgo,
    })
  );
});

// --- Public alerts ---

test("Only approved city_admin of that city can publish/update alerts; public can read active alerts", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  const bankA = testEnv.authenticatedContext(BANK_STAFF_A).firestore();
  const cityA = testEnv.authenticatedContext(CITY_STAFF_A).firestore();
  const cityB = testEnv.authenticatedContext(CITY_STAFF_B).firestore();

  await assertFails(
    bankA.collection("alerts").doc("a1").set({
      title: "Bank Alert",
      message: "Should fail",
      cityOfficeId: CITY_OFFICE_A,
      city: "Addis Ababa",
      severity: "high",
      active: true,
      createdByUid: BANK_STAFF_A,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    })
  );
  await assertFails(
    cityB.collection("alerts").doc("a1").set({
      title: "Wrong City",
      message: "Should fail",
      cityOfficeId: CITY_OFFICE_A,
      city: "Addis Ababa",
      severity: "high",
      active: true,
      createdByUid: CITY_STAFF_B,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    })
  );

  await assertSucceeds(
    cityA.collection("alerts").doc("a1").set({
      title: "Fake 200 ETB Alert",
      titleAm: "ሀሰተኛ 200 ብር ማስጠንቀቂያ",
      message: "Check serial series AB123 in Merkato.",
      cityOfficeId: CITY_OFFICE_A,
      city: "Addis Ababa",
      severity: "critical",
      denomination: 200,
      relatedSerial: "AB1234567",
      active: true,
      createdByUid: CITY_STAFF_A,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    })
  );

  await assertSucceeds(unauth.collection("alerts").where("active", "==", true).get());
  await assertSucceeds(unauth.collection("alerts").doc("a1").get());
});

// --- Fix 1: Verified matching email on staff registration ---

test("Fix 1: staff registration requires matching token email and email_verified == true", async () => {
  const uid = "verify_test_staff";
  const baseProfile = {
    uid,
    email: "staff@bank.et",
    displayName: "Verified Check",
    role: "bank",
    level: "staff",
    officeId: BANK_OFFICE_A,
    status: "pending",
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  };

  // Missing email_verified
  const missingVerified = testEnv.authenticatedContext(uid, {
    email: "staff@bank.et",
  }).firestore();
  await assertFails(missingVerified.collection("users").doc(uid).set(baseProfile));

  // Unverified email
  const unverified = testEnv.authenticatedContext(uid, {
    email: "staff@bank.et",
    email_verified: false,
  }).firestore();
  await assertFails(unverified.collection("users").doc(uid).set(baseProfile));

  // Verified email, but mismatched doc email
  const mismatched = testEnv.authenticatedContext(uid, {
    email: "other@bank.et",
    email_verified: true,
  }).firestore();
  await assertFails(mismatched.collection("users").doc(uid).set(baseProfile));

  // Verified and matching email succeeds
  const valid = testEnv.authenticatedContext(uid, {
    email: "staff@bank.et",
    email_verified: true,
  }).firestore();
  await assertSucceeds(valid.collection("users").doc(uid).set(baseProfile));
});

// --- Fix 2: Active office required for bank & city access ---

test("Fix 2: bank and city access requires caller's office to be active", async () => {
  const past = new Date(Date.now() - 60_000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("reports").doc("rep_submitted").set({
      reporterUid: PUBLIC_ANON,
      denomination: 100,
      serialNumber: "ACT111",
      confidence: 0.9,
      locationText: "Merkato",
      bankOfficeId: BANK_OFFICE_A,
      cityOfficeId: CITY_OFFICE_A,
      status: "submitted",
      scannedAt: past,
      createdAt: past,
      updatedAt: past,
    });
    await db.collection("reports").doc("rep_verified").set({
      reporterUid: PUBLIC_ANON,
      denomination: 200,
      serialNumber: "ACT222",
      confidence: 0.95,
      locationText: "Bole",
      bankOfficeId: BANK_OFFICE_A,
      cityOfficeId: CITY_OFFICE_A,
      status: "bank_verified",
      bankDecision: "counterfeit",
      bankUpdatedByUid: BANK_STAFF_A,
      scannedAt: past,
      createdAt: past,
      updatedAt: past,
    });
    await db.collection("alerts").doc("inactive_alert").set({
      title: "Draft Alert",
      message: "Not published yet",
      cityOfficeId: CITY_OFFICE_A,
      city: "Addis Ababa",
      severity: "medium",
      active: false,
      createdByUid: CITY_STAFF_A,
      createdAt: past,
      updatedAt: past,
    });
    // Deactivate both BANK_OFFICE_A and CITY_OFFICE_A
    await db.collection("offices").doc(BANK_OFFICE_A).update({ active: false });
    await db.collection("offices").doc(CITY_OFFICE_A).update({ active: false });
  });

  const bankMgrA = testEnv.authenticatedContext(BANK_MGR_A).firestore();
  const bankStaffA = testEnv.authenticatedContext(BANK_STAFF_A).firestore();
  const cityMgrA = testEnv.authenticatedContext(CITY_MGR_A).firestore();
  const cityStaffA = testEnv.authenticatedContext(CITY_STAFF_A).firestore();

  // Bank staff/manager blocked while BANK_OFFICE_A is inactive
  await assertFails(bankStaffA.collection("reports").doc("rep_submitted").get());
  await assertFails(
    bankStaffA.collection("reports").doc("rep_submitted").update({
      status: "bank_verified",
      bankDecision: "counterfeit",
      bankUpdatedByUid: BANK_STAFF_A,
      updatedAt: serverTimestamp(),
    })
  );
  await assertFails(bankMgrA.collection("users").doc(BANK_STAFF_A).get());
  await assertFails(
    bankMgrA.collection("users")
      .where("officeId", "==", BANK_OFFICE_A)
      .where("role", "==", "bank")
      .get()
  );
  await assertFails(
    bankMgrA.collection("users").doc(BANK_PENDING_A).update({
      status: "approved",
      updatedAt: serverTimestamp(),
    })
  );

  // City staff/manager blocked while CITY_OFFICE_A is inactive
  await assertFails(cityStaffA.collection("reports").doc("rep_verified").get());
  await assertFails(
    cityStaffA.collection("reports").doc("rep_verified").update({
      status: "investigating",
      cityUpdatedByUid: CITY_STAFF_A,
      updatedAt: serverTimestamp(),
    })
  );
  await assertFails(cityStaffA.collection("alerts").doc("inactive_alert").get());
  await assertFails(
    cityStaffA.collection("alerts").doc("new_inactive").set({
      title: "Blocked Alert",
      message: "Office is inactive",
      cityOfficeId: CITY_OFFICE_A,
      city: "Addis Ababa",
      severity: "high",
      active: true,
      createdByUid: CITY_STAFF_A,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    })
  );
  await assertFails(
    cityMgrA.collection("alerts").doc("inactive_alert").update({
      active: true,
      updatedAt: serverTimestamp(),
    })
  );
  await assertFails(cityMgrA.collection("users").doc(CITY_STAFF_A).get());
  await assertFails(
    cityMgrA.collection("users")
      .where("officeId", "==", CITY_OFFICE_A)
      .where("role", "==", "city_admin")
      .get()
  );

  // Users of an inactive office can still read their own profile and own office doc
  await assertSucceeds(bankStaffA.collection("users").doc(BANK_STAFF_A).get());
  await assertSucceeds(bankStaffA.collection("offices").doc(BANK_OFFICE_A).get());
});

// --- Fix 3: Alert city must match caller's office city ---

test("Fix 3: alert creation requires city to equal caller's office city", async () => {
  const cityStaffA = testEnv.authenticatedContext(CITY_STAFF_A).firestore();

  await assertFails(
    cityStaffA.collection("alerts").doc("bad_city_1").set({
      title: "Wrong City Alert",
      message: "City does not match office",
      cityOfficeId: CITY_OFFICE_A,
      city: "Adama",
      severity: "high",
      active: true,
      createdByUid: CITY_STAFF_A,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    })
  );

  await assertFails(
    cityStaffA.collection("alerts").doc("bad_city_case").set({
      title: "Wrong Case City",
      message: "Case does not match office",
      cityOfficeId: CITY_OFFICE_A,
      city: "addis ababa",
      severity: "high",
      active: true,
      createdByUid: CITY_STAFF_A,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    })
  );

  await assertSucceeds(
    cityStaffA.collection("alerts").doc("good_city").set({
      title: "Matching City Alert",
      message: "City matches Addis Ababa office",
      cityOfficeId: CITY_OFFICE_A,
      city: "Addis Ababa",
      severity: "high",
      active: true,
      createdByUid: CITY_STAFF_A,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    })
  );
});

// --- Fix 4: Only city manager can update alerts; staff can still create ---

test("Fix 4: city staff can create alerts, but only city manager of that office can update them", async () => {
  const cityStaffA = testEnv.authenticatedContext(CITY_STAFF_A).firestore();
  const cityMgrA = testEnv.authenticatedContext(CITY_MGR_A).firestore();
  const cityMgrB = "city_mgr_b";

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const past = new Date(Date.now() - 60_000);
    await ctx.firestore().collection("users").doc(cityMgrB).set({
      uid: cityMgrB,
      email: "cmgr.b@test.et",
      displayName: "City Mgr B",
      role: "city_admin",
      level: "manager",
      officeId: CITY_OFFICE_B,
      status: "approved",
      createdAt: past,
      updatedAt: past,
    });
  });
  const otherCityMgr = testEnv.authenticatedContext(cityMgrB).firestore();

  // Staff can create an alert
  await assertSucceeds(
    cityStaffA.collection("alerts").doc("staff_alert").set({
      title: "Staff Alert",
      message: "Initial report alert",
      cityOfficeId: CITY_OFFICE_A,
      city: "Addis Ababa",
      severity: "medium",
      active: true,
      createdByUid: CITY_STAFF_A,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    })
  );

  // Staff cannot update even the alert they created
  await assertFails(
    cityStaffA.collection("alerts").doc("staff_alert").update({
      title: "Edited by Staff",
      severity: "critical",
      updatedAt: serverTimestamp(),
    })
  );
  await assertFails(
    cityStaffA.collection("alerts").doc("staff_alert").update({
      active: false,
      updatedAt: serverTimestamp(),
    })
  );

  // Manager of a different city office cannot update
  await assertFails(
    otherCityMgr.collection("alerts").doc("staff_alert").update({
      active: false,
      updatedAt: serverTimestamp(),
    })
  );

  // Approved manager of CITY_OFFICE_A can update
  await assertSucceeds(
    cityMgrA.collection("alerts").doc("staff_alert").update({
      title: "Verified City Alert",
      severity: "critical",
      active: true,
      updatedAt: serverTimestamp(),
    })
  );
});

