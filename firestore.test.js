const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ADMIN_EMAIL = "bebbsjs587@gmail.com";
const ADMIN_UID = "admin_bebbs_001";
const ALICE_UID = "teacher_alice_001";
const BOB_UID = "teacher_bob_002";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validAiSettings(now = new Date(Date.now() - 1000)) {
  return {
    chatEnabled: true,
    examGenEnabled: true,
    bookExtractorEnabled: true,
    ocrGradingEnabled: true,
    templateCloneEnabled: true,
    chatRequiresPro: false,
    examGenRequiresPro: true,
    bookExtractorRequiresPro: true,
    ocrGradingRequiresPro: true,
    templateCloneRequiresPro: true,
    subscriptionPrice: 9.99,
    currencyCode: "USD",
    billingPeriodLabel: "شهري",
    paymentInstructions: "تواصل مع الإدارة لتفعيل باقة البرو.",
    supportContact: "0938076209",
    aiServerUrl: "https://bav.ghifaramamo.workers.dev",
    chatModelId: "llama-3.3-70b-versatile",
    ocrModelId: "meta-llama/llama-4-scout-17b-16e-instruct",
    freeUsageLimit: 10,
    proUsageLimit: 500,
    updatedByEmail: ADMIN_EMAIL,
    updatedAt: now,
  };
}

function validNewUser(uid, email, displayName, now = new Date(Date.now() - 1000)) {
  return {
    userId: uid,
    email,
    displayName,
    tier: "FREE",
    usageCount: 0,
    bonusCredits: 0,
    aiBlocked: false,
    accountBanned: false,
    upgradeStatus: "NONE",
    upgradeNote: "",
    createdAt: now,
    updatedAt: now,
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

test("Unauthenticated users cannot read or write app_config or users", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("app_config").doc("ai_settings").get());
  await assertFails(unauthDb.collection("app_config").doc("ai_settings").set(validAiSettings()));
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").get());
});

test("Verified admin can write app_config/ai_settings including https aiServerUrl; rejects non-https or non-admin", async () => {
  const verifiedAdminDb = testEnv
    .authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true })
    .firestore();
  const spoofedAdminDb = testEnv
    .authenticatedContext("spoof_uid", { email: ADMIN_EMAIL, email_verified: false })
    .firestore();
  const teacherDb = testEnv
    .authenticatedContext(ALICE_UID, { email: "alice@school.edu", email_verified: true })
    .firestore();

  await assertFails(spoofedAdminDb.collection("app_config").doc("ai_settings").set(validAiSettings()));
  await assertFails(teacherDb.collection("app_config").doc("ai_settings").set(validAiSettings()));
  await assertFails(verifiedAdminDb.collection("app_config").doc("other_doc").set(validAiSettings()));
  await assertFails(
    verifiedAdminDb.collection("app_config").doc("ai_settings").set({
      ...validAiSettings(),
      aiServerUrl: "http://insecure.example.com",
    })
  );

  await assertSucceeds(verifiedAdminDb.collection("app_config").doc("ai_settings").set(validAiSettings()));
  await assertSucceeds(
    verifiedAdminDb.collection("app_config").doc("ai_settings").update({
      chatModelId: "openai/gpt-oss-120b",
      ocrModelId: "",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    verifiedAdminDb.collection("app_config").doc("ai_settings").update({
      chatModelId: "m".repeat(161),
      updatedAt: new Date(Date.now() - 400),
    })
  );
  await assertFails(
    verifiedAdminDb.collection("app_config").doc("ai_settings").update({
      ocrModelId: 123,
      updatedAt: new Date(Date.now() - 400),
    })
  );
  await assertSucceeds(teacherDb.collection("app_config").doc("ai_settings").get());
  await assertFails(teacherDb.collection("app_config").doc("ai_settings").update({ freeUsageLimit: 9999 }));
  await assertFails(teacherDb.collection("app_config").doc("ai_settings").update({ chatModelId: "llama-3.1-8b-instant" }));
  await assertFails(teacherDb.collection("app_config").doc("ai_settings").update({ aiServerUrl: "https://evil.example.com" }));
  await assertFails(teacherDb.collection("app_config").get());
});

test("Teacher can create FREE unbanned user record only and cannot self-unblock, self-unban, or escalate", async () => {
  const aliceDb = testEnv
    .authenticatedContext(ALICE_UID, { email: "alice@school.edu", email_verified: true })
    .firestore();

  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).set(validNewUser(BOB_UID, "bob@school.edu", "Bob"))
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set({
      ...validNewUser(ALICE_UID, "alice@school.edu", "Alice"),
      tier: "PRO",
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set({
      ...validNewUser(ALICE_UID, "alice@school.edu", "Alice"),
      accountBanned: true,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set({
      ...validNewUser(ALICE_UID, "alice@school.edu", "Alice"),
      id: ALICE_UID,
    })
  );

  // Valid FREE create succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(validNewUser(ALICE_UID, "alice@school.edu", "Alice"))
  );

  // Usage increment by +1 succeeds, +5 or PRO escalation or aiBlocked/accountBanned tampering fails
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      usageCount: 1,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      usageCount: 10,
      updatedAt: new Date(Date.now() - 400),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      tier: "PRO",
      updatedAt: new Date(Date.now() - 400),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      aiBlocked: false,
      updatedAt: new Date(Date.now() - 400),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      accountBanned: false,
      updatedAt: new Date(Date.now() - 400),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      bonusCredits: 100,
      updatedAt: new Date(Date.now() - 400),
    })
  );

  // Submitting PENDING upgrade request succeeds; self-approving APPROVED fails
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      upgradeStatus: "PENDING",
      upgradeNote: "Ref #1024",
      updatedAt: new Date(Date.now() - 300),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      upgradeStatus: "APPROVED",
      upgradeNote: "Approved myself",
      updatedAt: new Date(Date.now() - 200),
    })
  );
});

test("Admin can toggle aiBlocked and accountBanned independently; blocked or banned user cannot increment usage", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(BOB_UID).set(
      validNewUser(BOB_UID, "bob@school.edu", "Bob", new Date(Date.now() - 5000))
    );
  });

  const bobDb = testEnv
    .authenticatedContext(BOB_UID, { email: "bob@school.edu", email_verified: true })
    .firestore();
  const aliceDb = testEnv
    .authenticatedContext(ALICE_UID, { email: "alice@school.edu", email_verified: true })
    .firestore();
  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true })
    .firestore();

  await assertFails(aliceDb.collection("users").doc(BOB_UID).get());
  await assertFails(aliceDb.collection("users").get());

  await assertSucceeds(adminDb.collection("users").get());

  // Admin disables AI only (accountBanned stays false)
  await assertSucceeds(
    adminDb.collection("users").doc(BOB_UID).update({
      aiBlocked: true,
      accountBanned: false,
      updatedAt: new Date(Date.now() - 2000),
    })
  );

  // Blocked user cannot increment usage or unblock themselves
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).update({
      usageCount: 1,
      updatedAt: new Date(Date.now() - 1500),
    })
  );
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).update({
      aiBlocked: false,
      updatedAt: new Date(Date.now() - 1400),
    })
  );

  // Admin bans account completely
  await assertSucceeds(
    adminDb.collection("users").doc(BOB_UID).update({
      tier: "FREE",
      aiBlocked: true,
      accountBanned: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Banned user cannot submit upgrade requests or unban/unblock themselves
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).update({
      upgradeStatus: "PENDING",
      upgradeNote: "Please unban",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).update({
      accountBanned: false,
      updatedAt: new Date(Date.now() - 400),
    })
  );
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).update({
      aiBlocked: false,
      updatedAt: new Date(Date.now() - 400),
    })
  );

  // Reject future server timestamp tampering
  await assertFails(
    adminDb.collection("users").doc(BOB_UID).update({
      tier: "FREE",
      updatedAt: new Date(Date.now() + 120000),
    })
  );
});
