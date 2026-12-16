package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class PlanTier(val wireValue: String, val label: String) {
    FREE("free", "Free"),
    ECONOMY("economy", "Economy"),
    PREMIUM("premium", "Premium");

    companion object {
        fun fromRaw(raw: String?): PlanTier = when (raw?.lowercase()?.trim()) {
            "economy" -> ECONOMY
            "premium" -> PREMIUM
            else -> FREE
        }
    }
}

enum class SubscriptionStatus(val wireValue: String, val label: String) {
    FREE("free", "Free"),
    PENDING_VERIFICATION("pending_verification", "Pending"),
    ACTIVE("active", "Active"),
    EXPIRED("expired", "Expired");

    companion object {
        fun fromRaw(raw: String?): SubscriptionStatus = when (raw?.lowercase()?.trim()) {
            "pending_verification" -> PENDING_VERIFICATION
            "active" -> ACTIVE
            "expired" -> EXPIRED
            else -> FREE
        }
    }
}

data class EffectiveSubscriptionInfo(
    val planTier: PlanTier,
    val status: SubscriptionStatus,
    val isPaidActive: Boolean,
    val canUseFoodScanner: Boolean,
    val canUseUnlimitedScans: Boolean,
    val canUseGymWorkouts: Boolean,
    val canUseTrainerChatbot: Boolean,
    val canUsePremiumInsights: Boolean,
    val scansUsedToday: Int,
    val dailyScanLimit: Int,
    val scansRemainingToday: Int,
    val daysRemaining: Int,
    val isExpiredByDate: Boolean,
    val requestedPlanTier: PlanTier? = null
)

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val fullName: String = "",
    val phoneNumber: String = "",
    val email: String = "",
    val age: Int = 25,
    val gender: String = "Male",
    val weightKg: Double = 70.0,
    val heightCm: Double = 175.0,
    val fitnessGoal: String = "Weight Loss",
    val activityLevel: String = "Moderately Active",
    val preferredLanguage: String = "en",
    val dailyCalorieGoal: Int = 2200,
    val onboardingCompleted: Boolean = false,
    val planTier: String = "free",
    val subscriptionStatus: String = "free",
    val requestedPlanTier: String? = null,
    val subscriptionStartDate: Timestamp? = null,
    val subscriptionEndDate: Timestamp? = null,
    val lastVerificationRequestAt: Timestamp? = null,
    val dailyScanCount: Int = 0,
    val dailyScanDateKey: String? = null,
    val waterGlassesToday: Int = 0,
    val waterDateKey: String? = null,
    val workoutStreak: Int = 0,
    val lastWorkoutDate: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MealLog(
    @DocumentId val id: String = "",
    val userId: String = "",
    val foodName: String = "",
    val portionSize: String = "",
    val calories: Int = 0,
    val proteinGrams: Double = 0.0,
    val carbsGrams: Double = 0.0,
    val fatsGrams: Double = 0.0,
    val fiberGrams: Double = 0.0,
    val micronutrients: String = "",
    val healthScore: Int = 7,
    val dietaryAdvice: String = "",
    val dateKey: String = "",
    val mealType: String = "Lunch",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class FoodAnalysisResult(
    val foodName: String,
    val portionSize: String,
    val calories: Int,
    val proteinGrams: Double,
    val carbsGrams: Double,
    val fatsGrams: Double,
    val fiberGrams: Double,
    val micronutrients: String,
    val healthScore: Int,
    val dietaryAdvice: String
)

data class ExerciseItem(
    val id: String = "",
    val name: String = "",
    val targetMuscle: String = "",
    val sets: Int = 3,
    val reps: String = "12 reps",
    val restSeconds: Int = 45
) {
    fun toMap(): Map<String, Any> = mapOf(
        "id" to id,
        "name" to name,
        "targetMuscle" to targetMuscle,
        "sets" to sets,
        "reps" to reps,
        "restSeconds" to restSeconds
    )
}

data class GeneratedWorkoutRoutine(
    val routineTitle: String,
    val focusArea: String,
    val exercises: List<ExerciseItem>
)

@Keep
@IgnoreExtraProperties
data class WorkoutLog(
    @DocumentId val id: String = "",
    val userId: String = "",
    val dateKey: String = "",
    val routineTitle: String = "",
    val focusArea: String = "",
    val exercises: List<Map<String, Any>> = emptyList(),
    val completedExerciseIds: List<String> = emptyList(),
    val totalExercises: Int = 0,
    val completed: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedExercises(): List<ExerciseItem> {
        return exercises.mapIndexed { index, map ->
            ExerciseItem(
                id = (map["id"] as? String).orEmpty().ifBlank { "ex_${index + 1}" },
                name = (map["name"] as? String).orEmpty().ifBlank { "Exercise ${index + 1}" },
                targetMuscle = (map["targetMuscle"] as? String).orEmpty().ifBlank { "Full Body" },
                sets = (map["sets"] as? Number)?.toInt() ?: 3,
                reps = (map["reps"] as? String).orEmpty().ifBlank { "12 reps" },
                restSeconds = (map["restSeconds"] as? Number)?.toInt() ?: 45
            )
        }
    }
}

@Keep
@IgnoreExtraProperties
data class VerificationRequest(
    @DocumentId val id: String = "",
    val userId: String = "",
    val fullName: String = "",
    val email: String = "",
    val phoneNumber: String = "",
    val paymentMethod: String = "Telebirr",
    val telebirrAccount: String = "0923242922",
    val requestedPlanTier: String = "premium",
    val status: String = "pending_verification",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class TrainerChatMessage(
    val id: String,
    val isUser: Boolean,
    val text: String
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
