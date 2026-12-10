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

test("Unauthenticated user cannot read or write profiles, devices, or rules", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const past = new Date(Date.now() - 2000);
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      planTier: "FREE",
      preferredLanguage: "ENGLISH",
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("rules").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("devices").get());
});

test("Owner can create FREE profile and update displayName/language, but cannot escalate planTier or spoof userId", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);

  // Reject creating with PRO_ANNUAL directly
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      planTier: "PRO_ANNUAL",
      preferredLanguage: "ENGLISH",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Valid create
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      email: "alice@example.com",
      planTier: "FREE",
      preferredLanguage: "ENGLISH",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Valid partial update
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      preferredLanguage: "ARABIC",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject planTier escalation on update
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      planTier: "LIFETIME",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject ghost field shadow update
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Cross-user isolation: Alice cannot read or write Bob's profile, devices, or rules", async () => {
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 5000);
  await assertSucceeds(
    bobDb.collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      displayName: "Bob",
      planTier: "FREE",
      preferredLanguage: "ENGLISH",
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertSucceeds(
    bobDb.collection("users").doc(BOB_UID).collection("rules").doc("rule_1").set({
      ruleType: "FILE_EXTENSIONS",
      rawValue: "pdf, docx",
      targetFolder: "Docs",
      priorityOrder: 0,
      createdAt: past,
      updatedAt: past,
    })
  );

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("users").doc(BOB_UID).get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("rules").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("devices").get());
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("rules").doc("rule_1").delete()
  );
});

test("Owner devices & rules subcollections: valid Kotlin payloads succeed, invalid id/extra fields/future timestamp fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const past = new Date(Date.now() - 5000);

  // Devices create + list + update + delete
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("devices").doc("android_s21").set({
      deviceName: "Samsung S21",
      platform: "ANDROID",
      appVersion: "1.0",
      lastSeenAt: past,
      createdAt: past,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("devices").orderBy("lastSeenAt", "desc").get()
  );

  // Rules create + list + update + delete (no @DocumentId `id` field in payload)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("rules").doc("rule_legal_1").set({
      ruleType: "FILENAME_KEYWORDS",
      rawValue: "عقد, هوية, contract",
      targetFolder: "Legal_and_IDs",
      priorityOrder: 0,
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("rules").orderBy("priorityOrder", "asc").get()
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("rules").doc("rule_legal_1").update({
      priorityOrder: 1,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("rules").doc("rule_future").set({
      ruleType: "FILE_EXTENSIONS",
      rawValue: "pdf",
      targetFolder: "PDFs",
      priorityOrder: 2,
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Reject @DocumentId `id` inside payload
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("rules").doc("rule_extra_id").set({
      id: "rule_extra_id",
      ruleType: "FILE_EXTENSIONS",
      rawValue: "pdf",
      targetFolder: "PDFs",
      priorityOrder: 2,
      createdAt: past,
      updatedAt: past,
    })
  );
});
