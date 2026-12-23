const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

const OWNER_UID = "owner_uid";
const OWNER_EMAIL = "fenetiteshome70@gmail.com";
const BANK_MGR_UID = "bank_mgr_1";
const BANK_STAFF_UID = "bank_staff_1";
const OTHER_BANK_MGR_UID = "bank_mgr_2";
const CITY_STAFF_UID = "city_staff_1";
const PUBLIC_UID = "public_user_1";

const BANK_OFFICE_ID = "bank_merkato";
const OTHER_BANK_OFFICE_ID = "bank_bole";
const CITY_OFFICE_ID = "city_addis";

const pastDate = (msAgo = 5000) => new Date(Date.now() - msAgo);

async function seedOfficesAndManagers() {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const t = pastDate(120000);
    await db.collection("offices").doc(BANK_OFFICE_ID).set({
      name: "CBE Merkato",
      type: "bank",
      city: "Addis Ababa",
      createdAt: t,
    });
    await db.collection("offices").doc(OTHER_BANK_OFFICE_ID).set({
      name: "CBE Bole",
      type: "bank",
      city: "Addis Ababa",
      createdAt: t,
    });
    await db.collection("offices").doc(CITY_OFFICE_ID).set({
      name: "Addis Ababa City Admin",
      type: "city_admin",
      city: "Addis Ababa",
      createdAt: t,
    });
    await db.collection("staffProfiles").doc(BANK_MGR_UID).set({
      userId: BANK_MGR_UID,
      fullName: "Merkato Manager",
      role: "bank",
      level: "manager",
      status: "active",
      officeId: BANK_OFFICE_ID,
      createdAt: t,
      updatedAt: t,
    });
    await db.collection("staffProfiles").doc(OTHER_BANK_MGR_UID).set({
      userId: OTHER_BANK_MGR_UID,
      fullName: "Bole Manager",
      role: "bank",
      level: "manager",
      status: "active",
      officeId: OTHER_BANK_OFFICE_ID,
      createdAt: t,
      updatedAt: t,
    });
    await db.collection("staffProfiles").doc(CITY_STAFF_UID).set({
      userId: CITY_STAFF_UID,
      fullName: "City Officer",
      role: "city_admin",
      level: "staff",
      status: "active",
      officeId: CITY_OFFICE_ID,
      createdAt: t,
      updatedAt: t,
    });
  });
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
  if (testEnv) {
    await testEnv.clearFirestore();
    await seedOfficesAndManagers();
  }
});

test("Public can read offices and cityAlerts but cannot create offices", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertSucceeds(unauth.collection("offices").get());
  await assertSucceeds(unauth.collection("cityAlerts").get());
  await assertFails(
    unauth.collection("offices").doc("fake_office").set({
      name: "Fake Bank",
      type: "bank",
      city: "Addis Ababa",
      createdAt: pastDate(),
    })
  );
});

test("Unverified owner email cannot create offices; verified owner can", async () => {
  const spoofedOwner = testEnv
    .authenticatedContext(OWNER_UID, { email: OWNER_EMAIL, email_verified: false })
    .firestore();
  await assertFails(
    spoofedOwner.collection("offices").doc("new_bank").set({
      name: "Spoof Bank",
      type: "bank",
      city: "Addis Ababa",
      createdAt: pastDate(),
    })
  );

  const verifiedOwner = testEnv
    .authenticatedContext(OWNER_UID, { email: OWNER_EMAIL, email_verified: true })
    .firestore();
  await assertSucceeds(
    verifiedOwner.collection("offices").doc("new_bank").set({
      name: "Verified Bank",
      type: "bank",
      city: "Addis Ababa",
      createdAt: pastDate(),
    })
  );
});

test("Staff registration forces staff + pending + office-derived role; no self-approval", async () => {
  const staffDb = testEnv.authenticatedContext(BANK_STAFF_UID).firestore();
  const t = pastDate();

  // Cannot self-assign manager or active
  await assertFails(
    staffDb.collection("staffProfiles").doc(BANK_STAFF_UID).set({
      userId: BANK_STAFF_UID,
      fullName: "New Teller",
      role: "bank",
      level: "manager",
      status: "pending",
      officeId: BANK_OFFICE_ID,
      createdAt: t,
      updatedAt: t,
    })
  );
  await assertFails(
    staffDb.collection("staffProfiles").doc(BANK_STAFF_UID).set({
      userId: BANK_STAFF_UID,
      fullName: "New Teller",
      role: "city_admin", // mismatched office type!
      level: "staff",
      status: "pending",
      officeId: BANK_OFFICE_ID,
      createdAt: t,
      updatedAt: t,
    })
  );

  // Valid pending staff signup
  await assertSucceeds(
    staffDb.collection("staffProfiles").doc(BANK_STAFF_UID).set({
      userId: BANK_STAFF_UID,
      fullName: "New Teller",
      role: "bank",
      level: "staff",
      status: "pending",
      officeId: BANK_OFFICE_ID,
      createdAt: t,
      updatedAt: t,
    })
  );

  // Cannot self-approve
  await assertFails(
    staffDb.collection("staffProfiles").doc(BANK_STAFF_UID).update({
      status: "active",
      approvedBy: BANK_STAFF_UID,
      approvedAt: pastDate(1000),
      updatedAt: pastDate(1000),
    })
  );

  // Manager from ANOTHER office cannot approve
  const otherMgrDb = testEnv.authenticatedContext(OTHER_BANK_MGR_UID).firestore();
  await assertFails(
    otherMgrDb.collection("staffProfiles").doc(BANK_STAFF_UID).update({
      status: "active",
      approvedBy: OTHER_BANK_MGR_UID,
      approvedAt: pastDate(1000),
      updatedAt: pastDate(1000),
    })
  );

  // Manager of the SAME office can list pending staff and approve
  const mgrDb = testEnv.authenticatedContext(BANK_MGR_UID).firestore();
  await assertSucceeds(
    mgrDb
      .collection("staffProfiles")
      .where("officeId", "==", BANK_OFFICE_ID)
      .where("status", "==", "pending")
      .get()
  );
  await assertSucceeds(
    mgrDb.collection("staffProfiles").doc(BANK_STAFF_UID).update({
      status: "active",
      approvedBy: BANK_MGR_UID,
      approvedAt: pastDate(1000),
      updatedAt: pastDate(1000),
    })
  );
});

test("Public report batch enforces cooldown and bank/city workflow transitions", async () => {
  const publicDb = testEnv.authenticatedContext(PUBLIC_UID).firestore();
  const t = pastDate();

  // Direct create without atomic reportLimits batch fails
  await assertFails(
    publicDb.collection("reports").doc("rep_no_limit").set({
      reporterUid: PUBLIC_UID,
      denomination: 200,
      serialNumber: "AB123456",
      locationText: "Merkato",
      notes: "Suspected note",
      bankOfficeId: BANK_OFFICE_ID,
      cityOfficeId: CITY_OFFICE_ID,
      status: "submitted",
      bankOutcome: "pending",
      bankNotes: "",
      cityNotes: "",
      createdAt: t,
      updatedAt: t,
    })
  );

  // Atomic batch write succeeds
  const batch1 = publicDb.batch();
  batch1.set(publicDb.collection("reportLimits").doc(PUBLIC_UID), {
    userId: PUBLIC_UID,
    lastReportAt: t,
    reportCount: 1,
  });
  batch1.set(publicDb.collection("reports").doc("rep_1"), {
    reporterUid: PUBLIC_UID,
    denomination: 200,
    serialNumber: "AB123456",
    locationText: "Merkato",
    notes: "Suspected note",
    bankOfficeId: BANK_OFFICE_ID,
    cityOfficeId: CITY_OFFICE_ID,
    status: "submitted",
    bankOutcome: "pending",
    bankNotes: "",
    cityNotes: "",
    createdAt: t,
    updatedAt: t,
  });
  await assertSucceeds(batch1.commit());

  // Immediate second report within 30s fails
  const batch2 = publicDb.batch();
  batch2.update(publicDb.collection("reportLimits").doc(PUBLIC_UID), {
    lastReportAt: pastDate(1000),
    reportCount: 2,
  });
  batch2.set(publicDb.collection("reports").doc("rep_2"), {
    reporterUid: PUBLIC_UID,
    denomination: 100,
    serialNumber: "CD999999",
    locationText: "Merkato",
    notes: "Spam",
    bankOfficeId: BANK_OFFICE_ID,
    cityOfficeId: CITY_OFFICE_ID,
    status: "submitted",
    bankOutcome: "pending",
    bankNotes: "",
    cityNotes: "",
    createdAt: pastDate(1000),
    updatedAt: pastDate(1000),
  });
  await assertFails(batch2.commit());

  // City admin cannot skip bank verification
  const cityDb = testEnv.authenticatedContext(CITY_STAFF_UID).firestore();
  await assertFails(
    cityDb.collection("reports").doc("rep_1").update({
      status: "investigating",
      cityNotes: "Skipping bank",
      cityUpdatedBy: CITY_STAFF_UID,
      cityUpdatedAt: pastDate(500),
      updatedAt: pastDate(500),
    })
  );

  // Wrong bank cannot verify
  const otherBankDb = testEnv.authenticatedContext(OTHER_BANK_MGR_UID).firestore();
  await assertFails(
    otherBankDb.collection("reports").doc("rep_1").update({
      status: "bank_verified",
      bankOutcome: "counterfeit",
      bankNotes: "Wrong branch",
      bankReviewedBy: OTHER_BANK_MGR_UID,
      bankReviewedAt: pastDate(500),
      updatedAt: pastDate(500),
    })
  );

  // Assigned bank marks counterfeit -> bank_verified
  const bankDb = testEnv.authenticatedContext(BANK_MGR_UID).firestore();
  await assertSucceeds(
    bankDb.collection("reports").where("bankOfficeId", "==", BANK_OFFICE_ID).get()
  );
  await assertSucceeds(
    bankDb.collection("reports").doc("rep_1").update({
      status: "bank_verified",
      bankOutcome: "counterfeit",
      bankNotes: "Confirmed fake watermark",
      bankReviewedBy: BANK_MGR_UID,
      bankReviewedAt: pastDate(500),
      updatedAt: pastDate(500),
    })
  );

  // City admin investigates and closes
  await assertSucceeds(
    cityDb.collection("reports").where("cityOfficeId", "==", CITY_OFFICE_ID).get()
  );
  await assertSucceeds(
    cityDb.collection("reports").doc("rep_1").update({
      status: "investigating",
      cityNotes: "Assigned inspector",
      cityUpdatedBy: CITY_STAFF_UID,
      cityUpdatedAt: pastDate(400),
      updatedAt: pastDate(400),
    })
  );
  await assertSucceeds(
    cityDb.collection("reports").doc("rep_1").update({
      status: "closed",
      cityNotes: "Case resolved",
      cityUpdatedBy: CITY_STAFF_UID,
      cityUpdatedAt: pastDate(300),
      updatedAt: pastDate(300),
    })
  );

  // Terminal lock: cannot reopen closed report
  await assertFails(
    cityDb.collection("reports").doc("rep_1").update({
      status: "investigating",
      cityNotes: "Reopen",
      cityUpdatedBy: CITY_STAFF_UID,
      cityUpdatedAt: pastDate(100),
      updatedAt: pastDate(100),
    })
  );
});

test("City admin can publish public alert; bank user cannot", async () => {
  const cityDb = testEnv.authenticatedContext(CITY_STAFF_UID).firestore();
  await assertSucceeds(
    cityDb.collection("cityAlerts").doc("alert_1").set({
      cityOfficeId: CITY_OFFICE_ID,
      title: "Fake 200 ETB warning",
      message: "Check the watermark and security thread around Merkato.",
      severity: "critical",
      createdBy: CITY_STAFF_UID,
      createdAt: pastDate(),
    })
  );

  const bankDb = testEnv.authenticatedContext(BANK_MGR_UID).firestore();
  await assertFails(
    bankDb.collection("cityAlerts").doc("alert_2").set({
      cityOfficeId: CITY_OFFICE_ID,
      title: "Unauthorized alert",
      message: "Should be blocked by rules.",
      severity: "warning",
      createdBy: BANK_MGR_UID,
      createdAt: pastDate(),
    })
  );
});
