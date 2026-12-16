package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class SubscriptionStatus(val wireValue: String, val label: String) {
    FREE("free", "Free Tier"),
    PENDING_VERIFICATION("pending_verification", "Pending Verification"),
    ACTIVE("active", "Premium Active"),
    EXPIRED("expired", "Expired");

    companion object {
        fun fromRaw(raw: String?): SubscriptionStatus {
            return entries.firstOrNull { it.wireValue == raw } ?: FREE
        }
    }
}

data class EffectiveSubscriptionInfo(
    val status: SubscriptionStatus,
    val isPremiumActive: Boolean,
    val daysRemaining: Int,
    val isExpiredByDate: Boolean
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
    val activityLevel: String = "Moderate",
    val dailyCalorieGoal: Int = 2100,
    val onboardingCompleted: Boolean = false,
    val subscriptionStatus: String = "free",
    val subscriptionStartDate: Timestamp? = null,
    val subscriptionEndDate: Timestamp? = null,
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
    val healthScore: Int = 7,
    val dietaryAdvice: String = "",
    val dateKey: String = "",
    val mealType: String = "Lunch",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ExerciseItem(
    val id: String = "",
    val name: String = "",
    val targetMuscle: String = "",
    val sets: Int = 3,
    val reps: String = "12",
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
        return exercises.mapIndexed { index, raw ->
            ExerciseItem(
                id = (raw["id"] as? String).takeUnless { it.isNullOrBlank() } ?: "ex_$index",
                name = (raw["name"] as? String) ?: "Exercise ${index + 1}",
                targetMuscle = (raw["targetMuscle"] as? String) ?: "Full Body",
                sets = (raw["sets"] as? Number)?.toInt() ?: 3,
                reps = (raw["reps"] as? String) ?: "12",
                restSeconds = (raw["restSeconds"] as? Number)?.toInt() ?: 45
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
    val status: String = "pending_verification",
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
    val healthScore: Int,
    val dietaryAdvice: String
)

data class GeneratedWorkoutRoutine(
    val routineTitle: String,
    val focusArea: String,
    val exercises: List<ExerciseItem>
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
