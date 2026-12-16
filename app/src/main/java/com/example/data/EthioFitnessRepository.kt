package com.example.data

import android.content.Context
import com.example.R
import com.example.core.EthioFitnessRules
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.model.ExerciseItem
import com.example.model.FoodAnalysisResult
import com.example.model.MealLog
import com.example.model.PlanTier
import com.example.model.UserProfile
import com.example.model.VerificationRequest
import com.example.model.WorkoutLog
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class EthioFitnessRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch" }
        val docRef = db.collection("users").document(userId)
        emitAll(
            docRef.snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else {
                        null
                    }
                }
                .catch { error ->
                    logStreamErrorIfActive(uid, error, OperationType.GET, docRef.path)
                    throw error
                }
        )
    }

    fun observeVerificationRequest(userId: String): Flow<VerificationRequest?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch" }
        val docRef = db.collection("verification_requests").document(userId)
        emitAll(
            docRef.snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(VerificationRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else {
                        null
                    }
                }
                .catch { error ->
                    logStreamErrorIfActive(uid, error, OperationType.GET, docRef.path)
                    throw error
                }
        )
    }

    fun observeTodayMeals(userId: String, dateKey: String): Flow<List<MealLog>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch" }
        val path = "users/$userId/meal_logs"
        emitAll(
            db.collection("users").document(userId).collection("meal_logs")
                .whereEqualTo("dateKey", dateKey)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(MealLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logStreamErrorIfActive(uid, error, OperationType.LIST, path)
                    throw error
                }
        )
    }

    fun observeRecentMeals(userId: String, sinceDateKey: String): Flow<List<MealLog>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch" }
        val path = "users/$userId/meal_logs"
        emitAll(
            db.collection("users").document(userId).collection("meal_logs")
                .whereGreaterThanOrEqualTo("dateKey", sinceDateKey)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(MealLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    logStreamErrorIfActive(uid, error, OperationType.LIST, path)
                    throw error
                }
        )
    }

    fun observeTodayWorkout(userId: String, dateKey: String): Flow<WorkoutLog?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch" }
        val docRef = db.collection("users").document(userId).collection("workout_logs").document(dateKey)
        emitAll(
            docRef.snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(WorkoutLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else {
                        null
                    }
                }
                .catch { error ->
                    logStreamErrorIfActive(uid, error, OperationType.GET, docRef.path)
                    throw error
                }
        )
    }

    fun observeRecentWorkouts(userId: String, sinceDateKey: String): Flow<List<WorkoutLog>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch" }
        val path = "users/$userId/workout_logs"
        emitAll(
            db.collection("users").document(userId).collection("workout_logs")
                .whereGreaterThanOrEqualTo("dateKey", sinceDateKey)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(WorkoutLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    logStreamErrorIfActive(uid, error, OperationType.LIST, path)
                    throw error
                }
        )
    }

    suspend fun saveUserProfile(
        fullName: String,
        phoneNumberRaw: String,
        email: String,
        age: Int,
        gender: String,
        weightKg: Double,
        heightCm: Double,
        fitnessGoal: String,
        activityLevel: String,
        preferredLanguage: String
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val normalizedPhone = EthioFitnessRules.normalizePhoneNumber(phoneNumberRaw)
            require(fullName.trim().length in 2..80) { "Full name must be 2 to 80 characters." }
            require(EthioFitnessRules.isValidEthiopianPhone(normalizedPhone)) {
                "Enter a valid Ethiopian phone number (09..., 07..., or +251...)."
            }
            require(age in 13..100) { "Age must be between 13 and 100." }
            require(weightKg in 25.0..350.0) { "Weight must be between 25 and 350 kg." }
            require(heightCm in 100.0..250.0) { "Height must be between 100 and 250 cm." }

            val dailyCalories = EthioFitnessRules.calculateDailyCalorieGoal(
                age = age,
                gender = gender,
                weightKg = weightKg,
                heightCm = heightCm,
                activityLevel = activityLevel,
                fitnessGoal = fitnessGoal
            )

            val docRef = db.collection("users").document(uid)
            docPath = docRef.path
            val existingSnapshot = docRef.get().await()

            if (!existingSnapshot.exists()) {
                val createPayload = mapOf(
                    "userId" to uid,
                    "fullName" to fullName.trim(),
                    "phoneNumber" to normalizedPhone,
                    "email" to email.trim(),
                    "age" to age,
                    "gender" to gender,
                    "weightKg" to weightKg,
                    "heightCm" to heightCm,
                    "fitnessGoal" to fitnessGoal,
                    "activityLevel" to activityLevel,
                    "preferredLanguage" to preferredLanguage,
                    "dailyCalorieGoal" to dailyCalories,
                    "onboardingCompleted" to true,
                    "planTier" to PlanTier.FREE.wireValue,
                    "subscriptionStatus" to "free",
                    "workoutStreak" to 0,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(createPayload).await()
            } else {
                val updatePayload = mapOf(
                    "fullName" to fullName.trim(),
                    "phoneNumber" to normalizedPhone,
                    "age" to age,
                    "gender" to gender,
                    "weightKg" to weightKg,
                    "heightCm" to heightCm,
                    "fitnessGoal" to fitnessGoal,
                    "activityLevel" to activityLevel,
                    "preferredLanguage" to preferredLanguage,
                    "dailyCalorieGoal" to dailyCalories,
                    "onboardingCompleted" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.update(updatePayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updatePreferredLanguage(languageCode: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val normalized = languageCode.trim().lowercase()
            require(normalized in setOf("en", "am", "om")) {
                "Unsupported language code: $languageCode"
            }
            val docRef = db.collection("users").document(uid)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "preferredLanguage" to normalized,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseFirestoreException) {
            if (e.code == FirebaseFirestoreException.Code.NOT_FOUND) {
                // Onboarding hasn't created users/{uid} yet; local pref is preserved until onboarding submit.
                Result.success(Unit)
            } else {
                handleFirestoreError(e, OperationType.UPDATE, docPath)
                Result.failure(e)
            }
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun incrementWaterGlass(
        dateKey: String,
        currentGlasses: Int,
        currentDateKey: String?
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
            docPath = docRef.path
            val base = if (currentDateKey == dateKey) currentGlasses else 0
            val next = (base + 1).coerceAtMost(40)
            docRef.update(
                mapOf(
                    "waterGlassesToday" to next,
                    "waterDateKey" to dateKey,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun incrementDailyScanCount(
        dateKey: String,
        currentCount: Int,
        currentDateKey: String?
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
            docPath = docRef.path
            val base = if (currentDateKey == dateKey) currentCount else 0
            val next = (base + 1).coerceAtMost(500)
            docRef.update(
                mapOf(
                    "dailyScanCount" to next,
                    "dailyScanDateKey" to dateKey,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun autoExpireSubscriptionIfNeeded(): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "subscriptionStatus" to "expired",
                    "planTier" to PlanTier.FREE.wireValue,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun submitTelebirrVerification(
        profile: UserProfile,
        selectedTier: PlanTier
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            require(selectedTier == PlanTier.ECONOMY || selectedTier == PlanTier.PREMIUM) {
                "Selected tier must be Economy or Premium."
            }

            // 1. Update users/{uid} with pending_verification + requestedPlanTier + serverTimestamp
            val userRef = db.collection("users").document(uid)
            docPath = userRef.path
            userRef.update(
                mapOf(
                    "subscriptionStatus" to "pending_verification",
                    "requestedPlanTier" to selectedTier.wireValue,
                    "lastVerificationRequestAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            // 2. Also persist verification_requests/{uid} for the private Admin portal queue
            val reqRef = db.collection("verification_requests").document(uid)
            docPath = reqRef.path
            val existing = reqRef.get().await()
            if (!existing.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "fullName" to profile.fullName.ifBlank { "EthioFitness User" },
                    "email" to profile.email,
                    "phoneNumber" to profile.phoneNumber,
                    "paymentMethod" to "Telebirr",
                    "telebirrAccount" to EthioFitnessRules.TELEBIRR_PHONE_NUMBER,
                    "requestedPlanTier" to selectedTier.wireValue,
                    "status" to "pending_verification",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                reqRef.set(payload).await()
            } else {
                reqRef.update(
                    mapOf(
                        "fullName" to profile.fullName.ifBlank { "EthioFitness User" },
                        "phoneNumber" to profile.phoneNumber,
                        "requestedPlanTier" to selectedTier.wireValue,
                        "status" to "pending_verification",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun logMeal(
        analysis: FoodAnalysisResult,
        mealType: String,
        dateKey: String
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/meal_logs"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("meal_logs").document()
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "foodName" to analysis.foodName.take(120).ifBlank { "Analyzed Meal" },
                "portionSize" to analysis.portionSize.take(100).ifBlank { "1 serving" },
                "calories" to analysis.calories.coerceIn(0, 5000),
                "proteinGrams" to analysis.proteinGrams.coerceIn(0.0, 500.0),
                "carbsGrams" to analysis.carbsGrams.coerceIn(0.0, 500.0),
                "fatsGrams" to analysis.fatsGrams.coerceIn(0.0, 500.0),
                "fiberGrams" to analysis.fiberGrams.coerceIn(0.0, 200.0),
                "micronutrients" to analysis.micronutrients.take(300).ifBlank { "Iron, Potassium, B-Vitamins" },
                "healthScore" to analysis.healthScore.coerceIn(1, 10),
                "dietaryAdvice" to analysis.dietaryAdvice.take(600).ifBlank { "Balanced portion." },
                "dateKey" to dateKey,
                "mealType" to mealType,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteMeal(mealId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/meal_logs/$mealId"
        return try {
            val uid = requireUserId()
            require(mealId.isNotBlank()) { "Meal ID must not be blank." }
            val docRef = db.collection("users").document(uid).collection("meal_logs").document(mealId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveWorkoutRoutine(
        dateKey: String,
        routineTitle: String,
        focusArea: String,
        exercises: List<ExerciseItem>
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/workout_logs/$dateKey"
        return try {
            val uid = requireUserId()
            require(exercises.isNotEmpty()) { "Workout must include at least one exercise." }
            val docRef = db.collection("users").document(uid).collection("workout_logs").document(dateKey)
            docPath = docRef.path
            val existing = docRef.get().await()
            val exerciseMaps = exercises.take(30).map { it.toMap() }
            if (!existing.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "dateKey" to dateKey,
                    "routineTitle" to routineTitle.take(120),
                    "focusArea" to focusArea.take(120),
                    "exercises" to exerciseMaps,
                    "completedExerciseIds" to emptyList<String>(),
                    "totalExercises" to exerciseMaps.size,
                    "completed" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            } else {
                docRef.update(
                    mapOf(
                        "routineTitle" to routineTitle.take(120),
                        "focusArea" to focusArea.take(120),
                        "exercises" to exerciseMaps,
                        "completedExerciseIds" to emptyList<String>(),
                        "totalExercises" to exerciseMaps.size,
                        "completed" to false,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleExerciseCompletion(
        dateKey: String,
        exerciseId: String,
        currentCompletedIds: List<String>,
        totalExercises: Int,
        currentStreak: Int,
        lastWorkoutDate: String?
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/workout_logs/$dateKey"
        return try {
            val uid = requireUserId()
            val updatedIds = if (exerciseId in currentCompletedIds) {
                currentCompletedIds - exerciseId
            } else {
                (currentCompletedIds + exerciseId).distinct()
            }
            val isNowAllCompleted = updatedIds.size >= totalExercises && totalExercises > 0
            val workoutRef = db.collection("users").document(uid).collection("workout_logs").document(dateKey)
            docPath = workoutRef.path
            workoutRef.update(
                mapOf(
                    "completedExerciseIds" to updatedIds,
                    "completed" to isNowAllCompleted,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            if (isNowAllCompleted && lastWorkoutDate != dateKey) {
                val userRef = db.collection("users").document(uid)
                userRef.update(
                    mapOf(
                        "workoutStreak" to (currentStreak + 1),
                        "lastWorkoutDate" to dateKey,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    private fun logStreamErrorIfActive(
        uid: String,
        error: Throwable,
        operationType: OperationType,
        path: String
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) return
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
    }
}
