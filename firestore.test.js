const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_ethio_123";
const BOB_UID = "bob_ethio_456";
const ADMIN_UID = "super_admin_999";
const ADMIN_DOC_UID = "designated_admin_uid_777";
const SUPER_ADMIN_EMAIL = "danitem077@gmail.com";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validUserPayload(uid, email = "alice@gmail.com") {
  const now = new Date(Date.now() - 2000);
  return {
    userId: uid,
    fullName: "Abebe Bikila",
    phoneNumber: "0923242922",
    email,
    age: 28,
    gender: "Male",
    weightKg: 68.5,
    heightCm: 178.0,
    fitnessGoal: "Endurance",
    activityLevel: "Active",
    dailyCalorieGoal: 2600,
    onboardingCompleted: true,
    subscriptionStatus: "free",
    workoutStreak: 0,
    createdAt: now,
    updatedAt: now,
  };
}

function validMealPayload(uid) {
  const now = new Date(Date.now() - 2000);
  return {
    userId: uid,
    foodName: "Injera with Shiro Wat",
    portionSize: "1 medium plate (420g)",
    calories: 540,
    proteinGrams: 19.5,
    carbsGrams: 84.0,
    fatsGrams: 12.0,
    fiberGrams: 11.5,
    healthScore: 8,
    dietaryAdvice: "Rich in plant protein and fiber; great fuel for endurance.",
    dateKey: "2026-12-16",
    mealType: "Lunch",
    createdAt: now,
    updatedAt: now,
  };
}

function validWorkoutPayload(uid) {
  const now = new Date(Date.now() - 2000);
  return {
    userId: uid,
    dateKey: "2026-12-16",
    routineTitle: "Addis Endurance Conditioning",
    focusArea: "Legs & Core",
    exercises: [
      {
        id: "ex_1",
        name: "Bulgarian Split Squats",
        targetMuscle: "Quads & Glutes",
        sets: 3,
        reps: "12 reps",
        restSeconds: 45,
      },
    ],
    completedExerciseIds: [],
    totalExercises: 1,
    completed: false,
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

test("Unauthenticated user: denied all reads and writes", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).set(validUserPayload(ALICE_UID)));
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("meal_logs").get());
  await assertFails(unauthDb.collection("verification_requests").get());
});

test("Regular user: can create and update own profile, but NEVER subscriptionStatus or subscriptionEndDate", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@gmail.com",
    email_verified: true,
  }).firestore();

  // Create own free profile
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).set(validUserPayload(ALICE_UID)));

  // Cannot create profile with active subscription or subscriptionEndDate
  await assertFails(
    aliceDb.collection("users").doc("fake_uid").set({
      ...validUserPayload("fake_uid"),
      userId: ALICE_UID,
    })
  );
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).set({
      ...validUserPayload(BOB_UID, "bob@gmail.com"),
      subscriptionStatus: "active",
      subscriptionEndDate: new Date(Date.now() + 86400000),
    })
  );

  // Regular user can update profile metrics
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      weightKg: 67.2,
      dailyCalorieGoal: 2550,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Regular user CANNOT escalate subscriptionStatus or subscriptionEndDate
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      subscriptionStatus: "active",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      subscriptionStatus: "pending_verification",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      subscriptionEndDate: new Date(Date.now() + 30 * 86400000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Ghost field & invalid Ethiopian phone rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      phoneNumber: "12345",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("User isolation: cannot read, list, or write another user's profile, meals, or workouts", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const adminBypass = ctx.firestore();
    await adminBypass.collection("users").doc(BOB_UID).set(validUserPayload(BOB_UID, "bob@gmail.com"));
    await adminBypass.collection("users").doc(BOB_UID).collection("meal_logs").doc("m1").set(validMealPayload(BOB_UID));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@gmail.com", email_verified: true }).firestore();

  await assertFails(aliceDb.collection("users").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).update({ fullName: "Hacked" }));
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("meal_logs").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("meal_logs").doc("m1").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("meal_logs").doc("m2").set(validMealPayload(ALICE_UID)));
});

test("Meal logs & workout logs: owner CRUD and query parity succeed; future timestamps and bad payloads fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).set(validUserPayload(ALICE_UID)));

  // Meal create, filtered query matching Kotlin repository, update, delete
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("meal_logs").doc("meal_1").set(validMealPayload(ALICE_UID))
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("meal_logs")
      .where("dateKey", "==", "2026-12-16")
      .get()
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("meal_logs").doc("meal_1").delete()
  );

  // Reject future timestamp & @DocumentId 'id' leak
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("meal_logs").doc("meal_bad").set({
      ...validMealPayload(ALICE_UID),
      createdAt: new Date(Date.now() + 60000),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("meal_logs").doc("meal_id_leak").set({
      id: "meal_id_leak",
      ...validMealPayload(ALICE_UID),
    })
  );

  // Workout create & completion toggle
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("workout_logs").doc("2026-12-16").set(validWorkoutPayload(ALICE_UID))
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("workout_logs").doc("2026-12-16").update({
      completedExerciseIds: ["ex_1"],
      completed: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Telebirr verification_requests: user can submit pending_verification, cannot self-approve", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("verification_requests").doc(ALICE_UID).set({
      userId: ALICE_UID,
      fullName: "Abebe Bikila",
      email: "alice@gmail.com",
      phoneNumber: "0923242922",
      paymentMethod: "Telebirr",
      telebirrAccount: "0923242922",
      status: "pending_verification",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Cannot self-approve
  await assertFails(
    aliceDb.collection("verification_requests").doc(ALICE_UID).update({
      status: "approved",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Email spoofing defense & Super-Admin exclusive subscription control", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const adminBypass = ctx.firestore();
    await adminBypass.collection("users").doc(ALICE_UID).set(validUserPayload(ALICE_UID));
    await adminBypass.collection("admins").doc(ADMIN_DOC_UID).set({ role: "super_admin" });
  });

  // Spoofed unverified admin email MUST be rejected
  const spoofedDb = testEnv.authenticatedContext("spoof_123", {
    email: SUPER_ADMIN_EMAIL,
    email_verified: false,
  }).firestore();
  await assertFails(spoofedDb.collection("users").get());
  await assertFails(
    spoofedDb.collection("users").doc(ALICE_UID).update({
      subscriptionStatus: "active",
      subscriptionStartDate: new Date(Date.now() - 1000),
      subscriptionEndDate: new Date(Date.now() + 30 * 86400000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Verified Super-Admin email CAN list users, activate 30-day premium, and revoke
  const superAdminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: SUPER_ADMIN_EMAIL,
    email_verified: true,
  }).firestore();

  await assertSucceeds(superAdminDb.collection("users").get());
  await assertSucceeds(
    superAdminDb.collection("users").doc(ALICE_UID).update({
      subscriptionStatus: "active",
      subscriptionStartDate: new Date(Date.now() - 1000),
      subscriptionEndDate: new Date(Date.now() + 30 * 86400000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Designated Super-Admin UID in /admins/{uid} CAN also revoke
  const uidAdminDb = testEnv.authenticatedContext(ADMIN_DOC_UID, {
    email: "delegate@ethiofitness.com",
    email_verified: true,
  }).firestore();
  await assertSucceeds(
    uidAdminDb.collection("users").doc(ALICE_UID).update({
      subscriptionStatus: "expired",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});
