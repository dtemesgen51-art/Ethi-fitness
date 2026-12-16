package com.example.data

import android.graphics.Bitmap
import android.util.Log
import com.example.model.ExerciseItem
import com.example.model.FoodAnalysisResult
import com.example.model.GeneratedWorkoutRoutine
import com.example.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import kotlin.math.max

private const val TAG = "GeminiNutritionAI"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

class GeminiFoodAndWorkoutService {

    private val foodResponseSchema = Schema.obj(
        properties = mapOf(
            "foodName" to Schema.string(description = "Identified dish name, including Ethiopian dishes like Injera with Shiro, Tibs, Beyaynetu, Kitfo, or international dishes"),
            "portionSize" to Schema.string(description = "Estimated serving size in household measures and approximate grams"),
            "calories" to Schema.integer(description = "Estimated total calories in kcal"),
            "proteinGrams" to Schema.double(description = "Estimated protein in grams"),
            "carbsGrams" to Schema.double(description = "Estimated carbohydrates in grams"),
            "fatsGrams" to Schema.double(description = "Estimated fats in grams"),
            "fiberGrams" to Schema.double(description = "Estimated dietary fiber in grams"),
            "healthScore" to Schema.integer(description = "Health alignment score from 1 to 10"),
            "dietaryAdvice" to Schema.string(description = "Concise, actionable nutrition guidance tailored to the user's fitness goal")
        )
    )

    private val workoutResponseSchema = Schema.obj(
        properties = mapOf(
            "routineTitle" to Schema.string(description = "Motivating title for today's workout routine"),
            "focusArea" to Schema.string(description = "Primary training focus, e.g. Upper Body Strength & Core"),
            "exercises" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "id" to Schema.string(description = "Short unique identifier like ex_1"),
                        "name" to Schema.string(description = "Clear exercise name"),
                        "targetMuscle" to Schema.string(description = "Primary target muscle group"),
                        "sets" to Schema.integer(description = "Recommended number of sets (2 to 5)"),
                        "reps" to Schema.string(description = "Recommended reps or duration, e.g. 12 reps or 45 sec"),
                        "restSeconds" to Schema.integer(description = "Rest duration between sets in seconds (30 to 120)")
                    )
                ),
                description = "List of 5 to 6 tailored exercises for today"
            )
        )
    )

    private fun foodConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = foodResponseSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun workoutConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = workoutResponseSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryFoodModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = foodConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackFoodModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = foodConfig(ThinkingLevel.MINIMAL)
        )
    }

    private val primaryWorkoutModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = workoutConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackWorkoutModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = workoutConfig(ThinkingLevel.MINIMAL)
        )
    }

    suspend fun analyzeMealImage(
        bitmap: Bitmap,
        profile: UserProfile
    ): FoodAnalysisResult {
        val scaledBitmap = scaleBitmapForVision(bitmap)
        val promptText = """
            Analyze this meal photograph as an expert sports nutritionist specializing in both Ethiopian cuisine (such as Injera, Shiro Wat, Misir Wat, Tibs, Doro Wat, Kitfo, Beyaynetu, Firfir, Genfo, Chechebsa) and international meals.
            User Context:
            - Primary Fitness Goal: ${profile.fitnessGoal}
            - Daily Calorie Target: ${profile.dailyCalorieGoal} kcal
            - Activity Level: ${profile.activityLevel}
            - Weight: ${profile.weightKg} kg, Height: ${profile.heightCm} cm

            Estimate realistic portion size from visual cues, compute calories and macronutrients (protein, carbs, fats, fiber), rate a healthScore (1-10) relative to the user's fitness goal, and provide concise dietaryAdvice (2-3 sentences max).
        """.trimIndent()

        val inputContent = content {
            image(scaledBitmap)
            text(promptText)
        }

        val rawJson = runWithFallback(primaryFoodModel, fallbackFoodModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(inputContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }

        if (rawJson.isBlank()) {
            throw IllegalStateException("Gemini returned an empty nutrition analysis.")
        }

        val json = JSONObject(rawJson)
        return FoodAnalysisResult(
            foodName = json.optString("foodName", "Analyzed Meal").ifBlank { "Analyzed Meal" },
            portionSize = json.optString("portionSize", "1 serving").ifBlank { "1 serving" },
            calories = json.optInt("calories", 350).coerceIn(0, 5000),
            proteinGrams = json.optDouble("proteinGrams", 15.0).coerceIn(0.0, 500.0),
            carbsGrams = json.optDouble("carbsGrams", 45.0).coerceIn(0.0, 500.0),
            fatsGrams = json.optDouble("fatsGrams", 12.0).coerceIn(0.0, 500.0),
            fiberGrams = json.optDouble("fiberGrams", 6.0).coerceIn(0.0, 200.0),
            healthScore = json.optInt("healthScore", 7).coerceIn(1, 10),
            dietaryAdvice = json.optString("dietaryAdvice", "Balanced meal aligned with your goal.")
                .ifBlank { "Balanced meal aligned with your goal." }
        )
    }

    suspend fun generateDailyWorkout(profile: UserProfile): GeneratedWorkoutRoutine {
        val promptText = """
            Create a personalized, high-energy daily workout routine for today tailored to this EthioFitness athlete:
            - Age: ${profile.age}, Gender: ${profile.gender}
            - Weight: ${profile.weightKg} kg, Height: ${profile.heightCm} cm
            - Primary Fitness Goal: ${profile.fitnessGoal}
            - Activity Level: ${profile.activityLevel}

            Include 5 to 6 practical exercises suitable for gym or bodyweight training, with exact sets (2-5), reps (e.g. "12 reps" or "45 sec"), targetMuscle, and restSeconds (30-120).
        """.trimIndent()

        val rawJson = runWithFallback(primaryWorkoutModel, fallbackWorkoutModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(promptText).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }

        if (rawJson.isBlank()) {
            throw IllegalStateException("Gemini returned an empty workout plan.")
        }

        val json = JSONObject(rawJson)
        val routineTitle = json.optString("routineTitle", "${profile.fitnessGoal} Power Session")
            .ifBlank { "${profile.fitnessGoal} Power Session" }
        val focusArea = json.optString("focusArea", "Full Body Conditioning")
            .ifBlank { "Full Body Conditioning" }
        val arr = json.getJSONArray("exercises")
        val exercises = (0 until arr.length()).map { idx ->
            val obj = arr.getJSONObject(idx)
            ExerciseItem(
                id = obj.optString("id", "ex_${idx + 1}").ifBlank { "ex_${idx + 1}" },
                name = obj.optString("name", "Exercise ${idx + 1}"),
                targetMuscle = obj.optString("targetMuscle", "Full Body"),
                sets = obj.optInt("sets", 3).coerceIn(1, 8),
                reps = obj.optString("reps", "12 reps"),
                restSeconds = obj.optInt("restSeconds", 45).coerceIn(15, 180)
            )
        }
        require(exercises.isNotEmpty()) { "Generated workout had no exercises." }
        return GeneratedWorkoutRoutine(
            routineTitle = routineTitle,
            focusArea = focusArea,
            exercises = exercises
        )
    }

    private fun scaleBitmapForVision(bitmap: Bitmap): Bitmap {
        val maxDim = 1024
        val largest = max(bitmap.width, bitmap.height)
        if (largest <= maxDim) return bitmap
        val ratio = maxDim.toFloat() / largest.toFloat()
        val targetWidth = (bitmap.width * ratio).toInt().coerceAtLeast(1)
        val targetHeight = (bitmap.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetWidth, targetHeight, true)
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }
}
