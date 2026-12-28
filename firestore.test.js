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
const OWNER_UID = "owner_karuna";
const OWNER_EMAIL = "namasudrakaruna2@gmail.com";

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
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

test("Unauthenticated users cannot read or write any collection", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection("Videos").get());
  await assertFails(db.collection("Users").doc(ALICE_UID).get());
  await assertFails(db.collection("FeatureFlags").get());
});

test("User cannot self-assign owner or admin role on create", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();
  const now = new Date(Date.now() - 1000);

  await assertFails(
    aliceDb.collection("Users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      email: "alice@example.com",
      username: "alice_star",
      displayName: "Alice",
      role: "owner",
      accountStatus: "active",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("Users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      email: "alice@example.com",
      username: "alice_star",
      displayName: "Alice",
      role: "user",
      accountStatus: "active",
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Spoofed unverified owner email is denied Owner access", async () => {
  const spoofDb = testEnv.authenticatedContext("spoof_1", {
    email: OWNER_EMAIL,
    email_verified: false,
  }).firestore();
  const now = new Date(Date.now() - 1000);

  await assertFails(
    spoofDb.collection("FeatureFlags").doc("ads_enabled").set({
      key: "ads_enabled",
      label: "Ads Enabled",
      enabled: false,
      updatedBy: "spoof_1",
      updatedAt: now,
    })
  );
});

test("Verified Owner can manage FeatureFlags and write ControlAuditLog", async () => {
  const ownerDb = testEnv.authenticatedContext(OWNER_UID, {
    email: OWNER_EMAIL,
    email_verified: true,
  }).firestore();
  const now = new Date(Date.now() - 1000);

  await assertSucceeds(
    ownerDb.collection("FeatureFlags").doc("ads_enabled").set({
      key: "ads_enabled",
      label: "Ads Enabled",
      description: "Enable ad delivery",
      enabled: true,
      updatedBy: OWNER_UID,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    ownerDb.collection("ControlAuditLog").doc("log_1").set({
      actorUid: OWNER_UID,
      actorEmail: OWNER_EMAIL,
      action: "toggle_feature_flag",
      target: "ads_enabled",
      previousValue: "false",
      newValue: "true",
      createdAt: now,
    })
  );
});

test("Normal user uploads auto-approve immediately; approved & legacy pending are listable; Owner can hide/delete", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ownerDb = testEnv.authenticatedContext(OWNER_UID, { email: OWNER_EMAIL, email_verified: true }).firestore();
  const now = new Date(Date.now() - 1000);

  // Normal user CANNOT create already hidden/removed/rejected video
  await assertFails(
    aliceDb.collection("Videos").doc("vid_bad_hidden").set({
      userId: ALICE_UID,
      creatorUsername: "alice_star",
      caption: "Invalid status hack",
      languageCode: "en-IN",
      category: "Music",
      status: "hidden",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Normal user uploads with status: approved (auto-approved immediately)
  await assertSucceeds(
    aliceDb.collection("Videos").doc("vid_auto_1").set({
      userId: ALICE_UID,
      creatorUsername: "alice_star",
      caption: "Auto-approved Mumbai reel",
      languageCode: "en-IN",
      category: "Dance",
      status: "approved",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Legacy pending video uploaded earlier
  await assertSucceeds(
    aliceDb.collection("Videos").doc("vid_1").set({
      userId: ALICE_UID,
      creatorUsername: "alice_star",
      caption: "Mumbai rain dance",
      languageCode: "en-IN",
      category: "Dance",
      status: "pending",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Bob (another normal user) sees BOTH immediately without Owner approval
  await assertSucceeds(bobDb.collection("Videos").doc("vid_auto_1").get());
  await assertSucceeds(bobDb.collection("Videos").doc("vid_1").get());
  await assertSucceeds(
    bobDb.collection("Videos").where("status", "in", ["approved", "pending"]).get()
  );

  // Bob CANNOT change Alice's video status
  await assertFails(
    bobDb.collection("Videos").doc("vid_auto_1").update({
      status: "removed",
      updatedAt: now,
    })
  );

  // Owner hides the auto-approved video; Bob can no longer read it
  await assertSucceeds(
    ownerDb.collection("Videos").doc("vid_auto_1").update({
      status: "hidden",
      updatedAt: now,
    })
  );
  await assertFails(bobDb.collection("Videos").doc("vid_auto_1").get());

  // Owner restores it or deletes it
  await assertSucceeds(
    ownerDb.collection("Videos").doc("vid_auto_1").delete()
  );
});

test("Private Saves and Payout Details are isolated per user", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 1000);

  await assertSucceeds(
    aliceDb.collection("Saves").doc(`vid_1_${ALICE_UID}`).set({
      videoId: "vid_1",
      userId: ALICE_UID,
      createdAt: now,
    })
  );
  await assertFails(bobDb.collection("Saves").doc(`vid_1_${ALICE_UID}`).get());

  await assertSucceeds(
    aliceDb.collection("CreatorPayoutDetails").doc(ALICE_UID).set({
      userId: ALICE_UID,
      accountHolderName: "Alice Star",
      payoutMethod: "UPI",
      maskedReference: "••••@okicici",
      verified: false,
      updatedAt: now,
    })
  );
  await assertFails(bobDb.collection("CreatorPayoutDetails").doc(ALICE_UID).get());
});

test("OwnerLicenses and OwnerSettings are strictly Owner-only", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();
  const ownerDb = testEnv.authenticatedContext(OWNER_UID, {
    email: OWNER_EMAIL,
    email_verified: true,
  }).firestore();
  const now = new Date(Date.now() - 1000);

  await assertFails(aliceDb.collection("OwnerLicenses").doc("owner_primary").get());
  await assertFails(aliceDb.collection("OwnerSettings").doc("master").get());

  await assertSucceeds(
    ownerDb.collection("OwnerLicenses").doc("owner_primary").set({
      ownerUid: OWNER_UID,
      ownerEmail: OWNER_EMAIL,
      ownerUsername: "karuna_777",
      licenseRefMasked: "IND-OWN-••••-777",
      status: "active",
      note: "Verified Owner License",
      updatedAt: now,
    })
  );

  await assertSucceeds(
    ownerDb.collection("OwnerSettings").doc("master").set({
      monetizationEnabled: false,
      advertisementsEnabled: false,
      creatorPaymentsEnabled: false,
      automaticPaymentsEnabled: false,
      adSchedulingEnabled: false,
      adPlaybackEnabled: false,
      adDurationSec: 15,
      adSkipEnabled: true,
      adSkipAfterSec: 3,
      adScheduleStatus: "stopped",
      adScheduleDays: 0,
      adScheduleMonths: 0,
      adScheduleYears: 0,
      adStartDate: "",
      adEndDate: "",
      adStartTime: "",
      adEndTime: "",
      updatedBy: OWNER_UID,
      updatedAt: now,
    })
  );

  await assertFails(aliceDb.collection("OwnerLicenses").doc("owner_primary").get());
  await assertFails(aliceDb.collection("OwnerSettings").doc("master").get());
});

test("OwnerPayments strictly enforces ₹0–₹50,000 cap and Owner-only access", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();
  const ownerDb = testEnv.authenticatedContext(OWNER_UID, {
    email: OWNER_EMAIL,
    email_verified: true,
  }).firestore();
  const now = new Date(Date.now() - 1000);

  // Normal user denied
  await assertFails(aliceDb.collection("OwnerPayments").get());

  // Over ₹50,000 denied even for Owner
  await assertFails(
    ownerDb.collection("OwnerPayments").doc("pay_over").set({
      creatorUid: ALICE_UID,
      creatorUsername: "alice_star",
      stage: "first",
      amountInr: 50001,
      status: "pending",
      scheduledFor: "",
      note: "Too high",
      approvedByUid: "",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Negative amount denied
  await assertFails(
    ownerDb.collection("OwnerPayments").doc("pay_neg").set({
      creatorUid: ALICE_UID,
      creatorUsername: "alice_star",
      stage: "first",
      amountInr: -10,
      status: "pending",
      scheduledFor: "",
      note: "Negative",
      approvedByUid: "",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Exact ₹0 and ₹50,000 allowed for Owner
  await assertSucceeds(
    ownerDb.collection("OwnerPayments").doc("pay_zero").set({
      creatorUid: ALICE_UID,
      creatorUsername: "alice_star",
      stage: "first",
      amountInr: 0,
      status: "pending",
      scheduledFor: "",
      note: "Hold ₹0",
      approvedByUid: "",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    ownerDb.collection("OwnerPayments").doc("pay_max").set({
      creatorUid: ALICE_UID,
      creatorUsername: "alice_star",
      stage: "second",
      amountInr: 50000,
      status: "approved",
      scheduledFor: "2026-12-31",
      note: "Max allowed",
      approvedByUid: OWNER_UID,
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("OwnerMedia and OwnerDeleteLogs are strictly Owner-only and logs are immutable", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();
  const ownerDb = testEnv.authenticatedContext(OWNER_UID, {
    email: OWNER_EMAIL,
    email_verified: true,
  }).firestore();
  const now = new Date(Date.now() - 1000);

  await assertFails(aliceDb.collection("OwnerMedia").get());
  await assertFails(aliceDb.collection("OwnerDeleteLogs").get());

  await assertSucceeds(
    ownerDb.collection("OwnerMedia").doc("media_1").set({
      fileName: "promo_launch.mp4",
      mediaType: "promo_video",
      mimeType: "video/mp4",
      sizeBytes: 1024000,
      localUriHint: "content://media/picker/1",
      title: "Launch Teaser",
      description: "Owner promo video",
      active: false,
      deleted: false,
      deletedAt: "",
      uploadedByUid: OWNER_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    ownerDb.collection("OwnerDeleteLogs").doc("del_1").set({
      targetType: "promo_video",
      targetId: "media_1",
      fileName: "promo_launch.mp4",
      actorUid: OWNER_UID,
      actorEmail: OWNER_EMAIL,
      actionLabel: "soft_deleted",
      dateLabel: "2026-12-20",
      createdAt: now,
    })
  );

  await assertFails(ownerDb.collection("OwnerDeleteLogs").doc("del_1").delete());
  await assertFails(aliceDb.collection("OwnerMedia").doc("media_1").get());
});

test("OwnerSettings enforces monetization views target <= 2,000,000 and money target <= 50,000", async () => {
  const ownerDb = testEnv.authenticatedContext(OWNER_UID, {
    email: OWNER_EMAIL,
    email_verified: true,
  }).firestore();
  const now = new Date(Date.now() - 1000);

  await assertFails(
    ownerDb.collection("OwnerSettings").doc("master").set({
      monetizationEnabled: false,
      monetizationViewsTarget: 2000001,
      advertisementsEnabled: false,
      creatorPaymentsEnabled: false,
      automaticPaymentsEnabled: false,
      adSchedulingEnabled: false,
      adPlaybackEnabled: false,
      adDurationSec: 15,
      adSkipEnabled: true,
      adSkipAfterSec: 3,
      adScheduleStatus: "stopped",
      adScheduleDays: 0,
      adScheduleMonths: 0,
      adScheduleYears: 0,
      adStartDate: "",
      adEndDate: "",
      adStartTime: "",
      adEndTime: "",
      updatedBy: OWNER_UID,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    ownerDb.collection("OwnerSettings").doc("master").set({
      monetizationEnabled: false,
      monetizationStatus: "off",
      automaticMonetizationEnabled: false,
      automaticCampaignActivationEnabled: false,
      monetizationTargetAmountInr: 50000,
      monetizationViewsTarget: 2000000,
      monetizationAutoRuleEnabled: false,
      advertisementsEnabled: false,
      creatorPaymentsEnabled: false,
      automaticPaymentsEnabled: false,
      adSchedulingEnabled: false,
      adPlaybackEnabled: false,
      adDurationSec: 15,
      adSkipEnabled: true,
      adSkipAfterSec: 3,
      adScheduleStatus: "stopped",
      adScheduleDays: 0,
      adScheduleMonths: 0,
      adScheduleYears: 0,
      adStartDate: "",
      adEndDate: "",
      adStartTime: "",
      adEndTime: "",
      updatedBy: OWNER_UID,
      updatedAt: now,
    })
  );
});

test("Signed-in users can read MusicTracks while only Owner can write", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();
  const ownerDb = testEnv.authenticatedContext(OWNER_UID, {
    email: OWNER_EMAIL,
    email_verified: true,
  }).firestore();
  const now = new Date(Date.now() - 1000);

  await assertFails(unauthDb.collection("MusicTracks").get());

  await assertSucceeds(
    ownerDb.collection("MusicTracks").doc("track_1").set({
      title: "Bihu Morning",
      singer: "Karuna",
      languageCode: "as",
      languageName: "Assamese",
      category: "Bihu / Folk",
      durationSec: 30,
      audioUrl: "https://example.com/bihu.mp3",
      copyrightConfirmed: true,
      active: true,
      addedByUid: OWNER_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(aliceDb.collection("MusicTracks").where("active", "==", true).get());
  await assertSucceeds(aliceDb.collection("MusicTracks").get());
  await assertSucceeds(aliceDb.collection("MusicTracks").doc("track_1").get());

  await assertFails(
    aliceDb.collection("MusicTracks").doc("track_2").set({
      title: "Unauthorized",
      singer: "Alice",
      languageCode: "hi",
      category: "Pop",
      durationSec: 15,
      copyrightConfirmed: true,
      active: true,
      addedByUid: ALICE_UID,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(aliceDb.collection("MusicTracks").doc("track_1").delete());
});


