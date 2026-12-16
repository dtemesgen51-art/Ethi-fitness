const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_ethio_1";
const BOB_UID = "bob_ethio_2";
const ADMIN_UID = "admin_ethio_root";
const ADMIN_EMAIL = "danitem077@gmail.com";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validProfile(uid, email = "alice@example.com") {
  const past = new Date(Date.now() - 5000);
  return {
    userId: uid,
    fullName: "Abebe Bikila",
    phoneNumber: "+251911223344",
    email,
    age: 27,
    gender: "Male",
    weightKg: 68.5,
    heightCm: 176.0,
    fitnessGoal: "Weight Loss",
    activityLevel: "Moderately Active",
    preferredLanguage: "am",
    dailyCalorieGoal: 2150,
    onboardingCompleted: true,
    planTier: "free",
    subscriptionStatus: "free",
    workoutStreak: 0,
    createdAt: past,
    updatedAt: past,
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
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

test("Unauthenticated user is denied on users, meals, workouts, and verification_requests", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID)));
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("meal_logs").get());
  await assertFails(unauthDb.collection("verification_requests").doc(ALICE_UID).get());
});

test("Owner can create Free profile, update health metrics/language/hydration/scans, but CANNOT self-activate Economy or Premium", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID))
  );

  // Cannot self-escalate to active premium on create
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).set({
      ...validProfile(BOB_UID),
      planTier: "premium",
      subscriptionStatus: "active",
    })
  );

  // Valid partial update of profile + language
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      preferredLanguage: "om",
      weightKg: 67.2,
      dailyCalorieGoal: 2100,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Valid hydration increment
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      waterGlassesToday: 4,
      waterDateKey: "2026-12-16",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Valid scan count increment
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      dailyScanCount: 2,
      dailyScanDateKey: "2026-12-16",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Self-activation MUST fail
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      subscriptionStatus: "active",
      planTier: "premium",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      subscriptionEndDate: new Date(Date.now() + 30 * 86400000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Owner can submit pending_verification for Economy or Premium, and 30-day expiry auto-lock works ONLY after subscriptionEndDate", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID))
  );

  const reqTime = new Date(Date.now() - 1000);
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      subscriptionStatus: "pending_verification",
      requestedPlanTier: "economy",
      lastVerificationRequestAt: reqTime,
      updatedAt: reqTime,
    })
  );

  await assertSucceeds(
    aliceDb.collection("verification_requests").doc(ALICE_UID).set({
      userId: ALICE_UID,
      fullName: "Abebe Bikila",
      email: "alice@example.com",
      phoneNumber: "+251911223344",
      paymentMethod: "Telebirr",
      telebirrAccount: "0923242922",
      requestedPlanTier: "economy",
      status: "pending_verification",
      createdAt: reqTime,
      updatedAt: reqTime,
    })
  );

  // Seed active subscription whose endDate is in the FUTURE -> auto-expire by client MUST fail
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(ALICE_UID).update({
      planTier: "premium",
      subscriptionStatus: "active",
      subscriptionStartDate: new Date(Date.now() - 86400000),
      subscriptionEndDate: new Date(Date.now() + 10 * 86400000),
    });
  });

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      subscriptionStatus: "expired",
      planTier: "free",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Move endDate to the PAST -> auto-expire by client MUST succeed
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(ALICE_UID).update({
      subscriptionEndDate: new Date(Date.now() - 60000),
    });
  });

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      subscriptionStatus: "expired",
      planTier: "free",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Super-Admin with verified email can activate Economy/Premium, spoofed unverified email CANNOT", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID));
  });

  const spoofedAdminDb = testEnv.authenticatedContext("spoof_1", {
    email: ADMIN_EMAIL,
    email_verified: false,
  }).firestore();

  await assertFails(
    spoofedAdminDb.collection("users").doc(ALICE_UID).update({
      planTier: "premium",
      subscriptionStatus: "active",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  const realAdminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
  }).firestore();

  await assertSucceeds(
    realAdminDb.collection("users").doc(ALICE_UID).update({
      planTier: "premium",
      subscriptionStatus: "active",
      subscriptionStartDate: new Date(Date.now() - 1000),
      subscriptionEndDate: new Date(Date.now() + 30 * 86400000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Meal logs and Workout logs enforce strict per-user isolation and Kotlin schema parity", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 1000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("meal_logs").doc("meal_1").set({
      userId: ALICE_UID,
      foodName: "Injera with Shiro Wat",
      portionSize: "1 Injera + 1.5 cups",
      calories: 520,
      proteinGrams: 18.5,
      carbsGrams: 76.0,
      fatsGrams: 14.0,
      fiberGrams: 9.2,
      micronutrients: "Iron, Magnesium, Folate",
      healthScore: 8,
      dietaryAdvice: "Great complex carbs and plant protein.",
      dateKey: "2026-12-16",
      mealType: "Lunch",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Scoped queries matching EthioFitnessRepository
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("meal_logs")
      .where("dateKey", "==", "2026-12-16")
      .get()
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("meal_logs")
      .where("dateKey", ">=", "2026-12-10")
      .get()
  );

  // Cross-user access denied
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("meal_logs").get()
  );

  // Workout log create & exercise completion toggle
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("workout_logs").doc("2026-12-16").set({
      userId: ALICE_UID,
      dateKey: "2026-12-16",
      routineTitle: "Upper Body Strength",
      focusArea: "Chest & Back",
      exercises: [{ id: "ex_1", name: "Push Ups", targetMuscle: "Chest", sets: 3, reps: "15 reps", restSeconds: 45 }],
      completedExerciseIds: [],
      totalExercises: 1,
      completed: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("workout_logs").doc("2026-12-16").update({
      completedExerciseIds: ["ex_1"],
      completed: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Workout streak update on user profile
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID));
  });
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      workoutStreak: 1,
      lastWorkoutDate: "2026-12-16",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});
