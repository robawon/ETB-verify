const { describe, it, before, after, beforeEach } = require('node:test');
const fs = require('node:fs');
const {
  initializeTestEnvironment,
  assertSucceeds,
  assertFails,
} = require('@firebase/rules-unit-testing');

const PROJECT_ID = 'demo-no-project';
const RULES = fs.readFileSync('firestore.rules', 'utf8');

const pastNow = () => new Date(Date.now() - 1000);
const futureDate = () => new Date(Date.now() + 60_000 * 60);

const validProfile = (uid) => ({
  userId: uid,
  displayName: 'Abebe Bekele',
  createdAt: pastNow(),
  updatedAt: pastNow(),
});

const validScan = (uid, overrides = {}) => ({
  userId: uid,
  denomination: 200,
  genuine: false,
  confidence: 0.92,
  serialNumber: 'BD1029384',
  latitude: 9.0345,
  longitude: 38.7360,
  locationName: 'Merkato',
  defectsSummary: 'Blurred watermark',
  notes: 'Checked under bright light',
  createdAt: pastNow(),
  updatedAt: pastNow(),
  ...overrides,
});

const validIncident = (uid, overrides = {}) => ({
  userId: uid,
  denomination: 200,
  serialNumber: 'BD1029384',
  riskLevel: 'HIGH',
  subCity: 'Addis Ketema',
  latitude: 9.0345,
  longitude: 38.7360,
  notes: 'Received at market stall',
  anonymous: true,
  dispatched: true,
  createdAt: pastNow(),
  updatedAt: pastNow(),
  ...overrides,
});

const validSharedAlert = (uid, overrides = {}) => ({
  userId: uid,
  visibility: 'COMMUNITY',
  denomination: 200,
  serialNumber: 'BD1029384',
  subCity: 'Addis Ketema',
  riskLevel: 'HIGH',
  latitude: 9.0345,
  longitude: 38.7360,
  createdAt: pastNow(),
  updatedAt: pastNow(),
  ...overrides,
});

let testEnv;

describe('ETB Verify Firestore Security Rules', () => {
  before(async () => {
    testEnv = await initializeTestEnvironment({
      projectId: PROJECT_ID,
      firestore: {
        rules: RULES,
        host: '127.0.0.1',
        port: 8085,
      },
    });
  });

  after(async () => {
    await testEnv.cleanup();
  });

  beforeEach(async () => {
    await testEnv.clearFirestore();
  });

  it('denies unauthenticated reads and writes across all collections', async () => {
    const unauth = testEnv.unauthenticatedContext().firestore();
    await assertFails(unauth.collection('users').doc('alice').get());
    await assertFails(unauth.collection('users').doc('alice').set(validProfile('alice')));
    await assertFails(unauth.collection('users').doc('alice').collection('scans').get());
    await assertFails(unauth.collection('incident_reports').where('userId', '==', 'alice').get());
    await assertFails(unauth.collection('shared_alerts').where('visibility', '==', 'COMMUNITY').get());
  });

  it('allows owner to create, get, and update their profile while blocking cross-user access and list', async () => {
    const alice = testEnv.authenticatedContext('alice').firestore();
    const bob = testEnv.authenticatedContext('bob').firestore();

    await assertSucceeds(alice.collection('users').doc('alice').set(validProfile('alice')));
    await assertSucceeds(alice.collection('users').doc('alice').get());
    await assertFails(alice.collection('users').get());

    // Partial update allowed fields only
    await assertSucceeds(
      alice.collection('users').doc('alice').update({
        displayName: 'Abebe B.',
        updatedAt: pastNow(),
      })
    );

    // Reject immutable createdAt modification
    await assertFails(
      alice.collection('users').doc('alice').update({
        createdAt: pastNow(),
        updatedAt: pastNow(),
      })
    );

    // Cross-user blocked
    await assertFails(bob.collection('users').doc('alice').get());
    await assertFails(bob.collection('users').doc('alice').update({ displayName: 'Mallory', updatedAt: pastNow() }));
    await assertFails(bob.collection('users').doc('alice').delete());

    // Reject ghost fields and future timestamp
    await assertFails(
      bob.collection('users').doc('bob').set({ ...validProfile('bob'), role: 'admin' })
    );
    await assertFails(
      bob.collection('users').doc('bob').set({ ...validProfile('bob'), createdAt: futureDate() })
    );
  });

  it('enforces owner isolation, optional localPhotoPath, and bounds on /users/{uid}/scans', async () => {
    const alice = testEnv.authenticatedContext('alice').firestore();
    const bob = testEnv.authenticatedContext('bob').firestore();

    // Create without optional localPhotoPath
    await assertSucceeds(
      alice.collection('users').doc('alice').collection('scans').doc('scan_1').set(validScan('alice'))
    );
    // Create with optional localPhotoPath
    await assertSucceeds(
      alice
        .collection('users')
        .doc('alice')
        .collection('scans')
        .doc('scan_2')
        .set(validScan('alice', { localPhotoPath: '/data/user/0/com.example/files/scan_photos/a.jpg' }))
    );

    // Owner list & get succeed
    await assertSucceeds(alice.collection('users').doc('alice').collection('scans').get());
    await assertSucceeds(alice.collection('users').doc('alice').collection('scans').doc('scan_1').get());

    // Cross-user read/list/write/delete denied
    await assertFails(bob.collection('users').doc('alice').collection('scans').get());
    await assertFails(bob.collection('users').doc('alice').collection('scans').doc('scan_1').get());
    await assertFails(bob.collection('users').doc('alice').collection('scans').doc('scan_1').delete());

    // Invalid confidence / denomination / ghost field / oversized string rejected
    await assertFails(
      alice.collection('users').doc('alice').collection('scans').doc('bad_conf').set(validScan('alice', { confidence: 1.5 }))
    );
    await assertFails(
      alice.collection('users').doc('alice').collection('scans').doc('bad_denom').set(validScan('alice', { denomination: 999 }))
    );
    await assertFails(
      alice.collection('users').doc('alice').collection('scans').doc('bad_field').set(validScan('alice', { id: 'scan_x' }))
    );
    await assertFails(
      alice
        .collection('users')
        .doc('alice')
        .collection('scans')
        .doc('bad_serial')
        .set(validScan('alice', { serialNumber: 'A'.repeat(65) }))
    );

    // Partial update & delete
    await assertSucceeds(
      alice.collection('users').doc('alice').collection('scans').doc('scan_1').update({
        notes: 'Verified counterfeit with UV lamp',
        updatedAt: pastNow(),
      })
    );
    await assertSucceeds(
      alice.collection('users').doc('alice').collection('scans').doc('scan_1').delete()
    );
  });

  it('requires userId filter on incident_reports list and keeps reports owner-only', async () => {
    const alice = testEnv.authenticatedContext('alice').firestore();
    const bob = testEnv.authenticatedContext('bob').firestore();

    await assertSucceeds(
      alice.collection('incident_reports').doc('rpt_1').set(validIncident('alice'))
    );
    await assertFails(
      alice.collection('incident_reports').doc('rpt_spoof').set(validIncident('bob'))
    );

    // Unfiltered list denied even for signed-in user
    await assertFails(alice.collection('incident_reports').get());

    // Filtered owner query succeeds
    await assertSucceeds(
      alice.collection('incident_reports').where('userId', '==', 'alice').get()
    );

    // Cross-user query/get/delete denied
    await assertFails(bob.collection('incident_reports').where('userId', '==', 'alice').get());
    await assertFails(bob.collection('incident_reports').doc('rpt_1').get());
    await assertFails(bob.collection('incident_reports').doc('rpt_1').delete());

    // Invalid riskLevel rejected
    await assertFails(
      alice.collection('incident_reports').doc('rpt_bad_risk').set(validIncident('alice', { riskLevel: 'EXTREME' }))
    );
  });

  it('allows community query on shared_alerts, forbids PII fields, and restricts mutation to owner', async () => {
    const alice = testEnv.authenticatedContext('alice').firestore();
    const bob = testEnv.authenticatedContext('bob').firestore();

    await assertSucceeds(
      alice.collection('shared_alerts').doc('alt_1').set(validSharedAlert('alice'))
    );

    // PII fields (notes, email, displayName) must be rejected
    await assertFails(
      alice.collection('shared_alerts').doc('alt_pii').set({ ...validSharedAlert('alice'), notes: 'my phone 0911...' })
    );
    await assertFails(
      alice.collection('shared_alerts').doc('alt_email').set({ ...validSharedAlert('alice'), email: 'a@b.com' })
    );

    // Non-COMMUNITY visibility rejected
    await assertFails(
      alice.collection('shared_alerts').doc('alt_priv').set(validSharedAlert('alice', { visibility: 'PRIVATE' }))
    );

    // Unfiltered list denied; filtered COMMUNITY list succeeds for Bob too
    await assertFails(bob.collection('shared_alerts').get());
    await assertSucceeds(
      bob.collection('shared_alerts').where('visibility', '==', 'COMMUNITY').get()
    );
    await assertSucceeds(bob.collection('shared_alerts').doc('alt_1').get());

    // Bob cannot update or delete Alice's alert
    await assertFails(
      bob.collection('shared_alerts').doc('alt_1').update({ riskLevel: 'LOW', updatedAt: pastNow() })
    );
    await assertFails(bob.collection('shared_alerts').doc('alt_1').delete());

    // Alice can update and delete her alert
    await assertSucceeds(
      alice.collection('shared_alerts').doc('alt_1').update({ riskLevel: 'MEDIUM', updatedAt: pastNow() })
    );
    await assertSucceeds(alice.collection('shared_alerts').doc('alt_1').delete());
  });
});
