package com.example.ui

import android.app.Application
import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.AppLanguage
import com.example.core.EthioFitnessRules
import com.example.core.LanguagePreferences
import com.example.data.EthioFitnessRepository
import com.example.data.GeminiFoodAndWorkoutService
import com.example.model.EffectiveSubscriptionInfo
import com.example.model.FoodAnalysisResult
import com.example.model.MealLog
import com.example.model.PlanTier
import com.example.model.SubscriptionStatus
import com.example.model.TrainerChatMessage
import com.example.model.UiState
import com.example.model.UserProfile
import com.example.model.VerificationRequest
import com.example.model.WorkoutLog
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface FoodScannerUiState {
    data object Idle : FoodScannerUiState
    data class Analyzing(val previewBitmap: Bitmap) : FoodScannerUiState
    data class ResultReady(val previewBitmap: Bitmap, val result: FoodAnalysisResult) : FoodScannerUiState
    data class Error(val message: String, val previewBitmap: Bitmap? = null) : FoodScannerUiState
}

sealed interface WorkoutGenerationState {
    data object Idle : WorkoutGenerationState
    data object Generating : WorkoutGenerationState
    data class Error(val message: String) : WorkoutGenerationState
}

@OptIn(ExperimentalCoroutinesApi::class)
class EthioFitnessViewModel(
    application: Application,
    private val repository: EthioFitnessRepository,
    private val aiService: GeminiFoodAndWorkoutService,
    val currentUserId: String,
    val userEmail: String,
    val initialDisplayName: String
) : AndroidViewModel(application) {

    private val dateKey: String = EthioFitnessRules.todayDateKey()
    private val sevenDaysAgoKey: String = EthioFitnessRules.daysAgoDateKey(6)

    private val _currentLanguage = MutableStateFlow(LanguagePreferences.loadLanguage(application))
    val currentLanguage: StateFlow<AppLanguage> = _currentLanguage.asStateFlow()

    private val _scannerState = MutableStateFlow<FoodScannerUiState>(FoodScannerUiState.Idle)
    val scannerState: StateFlow<FoodScannerUiState> = _scannerState.asStateFlow()

    private val _workoutGenState = MutableStateFlow<WorkoutGenerationState>(WorkoutGenerationState.Idle)
    val workoutGenState: StateFlow<WorkoutGenerationState> = _workoutGenState.asStateFlow()

    private val _isSavingProfile = MutableStateFlow(false)
    val isSavingProfile: StateFlow<Boolean> = _isSavingProfile.asStateFlow()

    private val _isSubmittingPayment = MutableStateFlow(false)
    val isSubmittingPayment: StateFlow<Boolean> = _isSubmittingPayment.asStateFlow()

    private val _isLoggingMeal = MutableStateFlow(false)
    val isLoggingMeal: StateFlow<Boolean> = _isLoggingMeal.asStateFlow()

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    private val _showUpgradeModal = MutableStateFlow(false)
    val showUpgradeModal: StateFlow<Boolean> = _showUpgradeModal.asStateFlow()

    private val _preselectedPlanTier = MutableStateFlow(PlanTier.PREMIUM)
    val preselectedPlanTier: StateFlow<PlanTier> = _preselectedPlanTier.asStateFlow()

    private val _showTrainerChat = MutableStateFlow(false)
    val showTrainerChat: StateFlow<Boolean> = _showTrainerChat.asStateFlow()

    private val _trainerMessages = MutableStateFlow(
        listOf(
            TrainerChatMessage(
                id = "welcome",
                isUser = false,
                text = "Selam! I'm Trainer, your Gemini AI fitness & nutrition coach. Ask me about Ethiopian meals, protein targets, or your gym routine!"
            )
        )
    )
    val trainerMessages: StateFlow<List<TrainerChatMessage>> = _trainerMessages.asStateFlow()

    private val _trainerStreamingText = MutableStateFlow<String?>(null)
    val trainerStreamingText: StateFlow<String?> = _trainerStreamingText.asStateFlow()

    private val _isTrainerResponding = MutableStateFlow(false)
    val isTrainerResponding: StateFlow<Boolean> = _isTrainerResponding.asStateFlow()

    private val _trainerError = MutableStateFlow<String?>(null)
    val trainerError: StateFlow<String?> = _trainerError.asStateFlow()

    private val _smartMealIdeasState = MutableStateFlow<UiState<String>?>(null)
    val smartMealIdeasState: StateFlow<UiState<String>?> = _smartMealIdeasState.asStateFlow()

    private var hasTriggeredAutoExpire = false
    private var lastFirestoreLanguage: String? = null
    private var pendingLanguageCode: String? = null
    private var languagePersistJob: Job? = null

    val userProfileState: StateFlow<UiState<UserProfile?>> =
        repository.observeUserProfile(currentUserId)
            .toUiStateFlow("Failed to load profile")
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val verificationRequestState: StateFlow<UiState<VerificationRequest?>> =
        repository.observeVerificationRequest(currentUserId)
            .toUiStateFlow("Failed to load verification status")
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val todayMealsState: StateFlow<UiState<List<MealLog>>> =
        repository.observeTodayMeals(currentUserId, dateKey)
            .toUiStateFlow("Failed to load today's meals")
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val recentMealsState: StateFlow<UiState<List<MealLog>>> =
        repository.observeRecentMeals(currentUserId, sevenDaysAgoKey)
            .toUiStateFlow("Failed to load weekly meals")
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val todayWorkoutState: StateFlow<UiState<WorkoutLog?>> =
        repository.observeTodayWorkout(currentUserId, dateKey)
            .toUiStateFlow("Failed to load today's workout")
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val recentWorkoutsState: StateFlow<UiState<List<WorkoutLog>>> =
        repository.observeRecentWorkouts(currentUserId, sevenDaysAgoKey)
            .toUiStateFlow("Failed to load weekly workouts")
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val effectiveSubscription: StateFlow<EffectiveSubscriptionInfo> = combine(
        userProfileState,
        verificationRequestState
    ) { profileUi, verifUi ->
        val profile = (profileUi as? UiState.Success)?.data
        val verif = (verifUi as? UiState.Success)?.data
        EthioFitnessRules.resolveEffectiveSubscription(profile, verif)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = EffectiveSubscriptionInfo(
            planTier = PlanTier.FREE,
            status = SubscriptionStatus.FREE,
            isPaidActive = false,
            canUseFoodScanner = false,
            canUseUnlimitedScans = false,
            canUseGymWorkouts = false,
            canUseTrainerChatbot = false,
            canUsePremiumInsights = false,
            scansUsedToday = 0,
            dailyScanLimit = 0,
            scansRemainingToday = 0,
            daysRemaining = 0,
            isExpiredByDate = false
        )
    )

    init {
        viewModelScope.launch {
            userProfileState.collect { state ->
                val profile = (state as? UiState.Success)?.data ?: return@collect
                // Sync preferred language from Firestore without overriding an in-flight user tap
                val profileLangCode = profile.preferredLanguage.trim().lowercase()
                if (profileLangCode in setOf("en", "am", "om")) {
                    if (pendingLanguageCode != null) {
                        if (profileLangCode == pendingLanguageCode) {
                            lastFirestoreLanguage = profileLangCode
                            pendingLanguageCode = null
                        }
                    } else if (profileLangCode != lastFirestoreLanguage) {
                        lastFirestoreLanguage = profileLangCode
                        val profileLang = AppLanguage.fromCode(profileLangCode)
                        if (profileLang != _currentLanguage.value) {
                            _currentLanguage.value = profileLang
                            LanguagePreferences.saveLanguage(getApplication(), profileLang)
                        }
                    }
                }
                // 30-Day Auto-Lock check: persist expired/free to Firestore when endDate has passed
                if (!hasTriggeredAutoExpire && EthioFitnessRules.needsAutoExpirationLock(profile)) {
                    hasTriggeredAutoExpire = true
                    repository.autoExpireSubscriptionIfNeeded()
                }
            }
        }
    }

    fun checkAndAutoExpireOnFeatureAccess() {
        val profile = (userProfileState.value as? UiState.Success)?.data ?: return
        if (!hasTriggeredAutoExpire && EthioFitnessRules.needsAutoExpirationLock(profile)) {
            hasTriggeredAutoExpire = true
            viewModelScope.launch {
                repository.autoExpireSubscriptionIfNeeded()
            }
        }
    }

    fun setLanguage(language: AppLanguage) {
        if (_currentLanguage.value == language && lastFirestoreLanguage == language.code) return
        _currentLanguage.value = language
        LanguagePreferences.saveLanguage(getApplication(), language)
        val profile = (userProfileState.value as? UiState.Success)?.data
        if (profile != null) {
            pendingLanguageCode = language.code
            languagePersistJob?.cancel()
            languagePersistJob = viewModelScope.launch {
                repository.updatePreferredLanguage(language.code)
                    .onSuccess {
                        lastFirestoreLanguage = language.code
                        if (pendingLanguageCode == language.code) {
                            pendingLanguageCode = null
                        }
                    }
                    .onFailure { err ->
                        if (pendingLanguageCode == language.code) {
                            pendingLanguageCode = null
                        }
                        _actionMessage.value = err.localizedMessage ?: "Failed to save language preference."
                    }
            }
        }
    }

    fun openUpgradeModal(preferredTier: PlanTier = PlanTier.PREMIUM) {
        _preselectedPlanTier.value = if (preferredTier == PlanTier.ECONOMY) PlanTier.ECONOMY else PlanTier.PREMIUM
        _showUpgradeModal.value = true
    }

    fun dismissUpgradeModal() {
        _showUpgradeModal.value = false
    }

    fun openTrainerChat() {
        checkAndAutoExpireOnFeatureAccess()
        _showTrainerChat.value = true
    }

    fun dismissTrainerChat() {
        _showTrainerChat.value = false
    }

    fun clearActionMessage() {
        _actionMessage.value = null
    }

    fun showActionMessage(message: String) {
        _actionMessage.value = message
    }

    fun saveProfile(
        fullName: String,
        phoneNumber: String,
        age: Int,
        gender: String,
        weightKg: Double,
        heightCm: Double,
        fitnessGoal: String,
        activityLevel: String,
        preferredLanguage: AppLanguage,
        onSuccess: () -> Unit = {}
    ) {
        _currentLanguage.value = preferredLanguage
        LanguagePreferences.saveLanguage(getApplication(), preferredLanguage)

        viewModelScope.launch {
            _isSavingProfile.value = true
            val result = repository.saveUserProfile(
                fullName = fullName,
                phoneNumberRaw = phoneNumber,
                email = userEmail,
                age = age,
                gender = gender,
                weightKg = weightKg,
                heightCm = heightCm,
                fitnessGoal = fitnessGoal,
                activityLevel = activityLevel,
                preferredLanguage = preferredLanguage.code
            )
            _isSavingProfile.value = false
            result.onSuccess {
                _actionMessage.value = "Profile saved successfully."
                onSuccess()
            }.onFailure { err ->
                _actionMessage.value = err.localizedMessage ?: "Failed to save profile."
            }
        }
    }

    fun addWaterGlass() {
        val profile = (userProfileState.value as? UiState.Success)?.data ?: return
        viewModelScope.launch {
            repository.incrementWaterGlass(dateKey, profile.waterGlassesToday, profile.waterDateKey)
                .onFailure { err ->
                    _actionMessage.value = err.localizedMessage ?: "Could not log water."
                }
        }
    }

    fun submitTelebirrVerification(selectedTier: PlanTier, onRedirectToTelegram: () -> Unit) {
        val profile = (userProfileState.value as? UiState.Success)?.data
        if (profile == null) {
            _actionMessage.value = "Complete your profile first before upgrading."
            return
        }
        viewModelScope.launch {
            _isSubmittingPayment.value = true
            val result = repository.submitTelebirrVerification(profile, selectedTier)
            _isSubmittingPayment.value = false
            result.onSuccess {
                hasTriggeredAutoExpire = false
                _showUpgradeModal.value = false
                _actionMessage.value = "Status set to pending verification. Send your Telebirr screenshot on Telegram."
                onRedirectToTelegram()
            }.onFailure { err ->
                _actionMessage.value = err.localizedMessage ?: "Could not submit verification request."
            }
        }
    }

    fun analyzeMealPhoto(bitmap: Bitmap) {
        checkAndAutoExpireOnFeatureAccess()
        val profile = (userProfileState.value as? UiState.Success)?.data
        val sub = effectiveSubscription.value
        if (!sub.canUseFoodScanner) {
            openUpgradeModal(PlanTier.ECONOMY)
            return
        }
        if (!sub.canUseUnlimitedScans && sub.scansRemainingToday <= 0) {
            _actionMessage.value = "Daily Economy scan limit (5/5) reached. Upgrade to Premium for unlimited scans."
            openUpgradeModal(PlanTier.PREMIUM)
            return
        }
        if (profile == null) {
            _scannerState.value = FoodScannerUiState.Error("Profile not loaded yet.", bitmap)
            return
        }

        viewModelScope.launch {
            _scannerState.value = FoodScannerUiState.Analyzing(bitmap)
            try {
                val result = aiService.analyzeMealImage(bitmap, profile, _currentLanguage.value)
                repository.incrementDailyScanCount(dateKey, profile.dailyScanCount, profile.dailyScanDateKey)
                _scannerState.value = FoodScannerUiState.ResultReady(bitmap, result)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI food scan timed out", e)
                _scannerState.value = FoodScannerUiState.Error(
                    "Food scan timed out. Please check your connection and try again.",
                    bitmap
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI food scan failed", e)
                _scannerState.value = FoodScannerUiState.Error(
                    e.localizedMessage ?: "Could not analyze food image. Please try another photo.",
                    bitmap
                )
            }
        }
    }

    fun resetScanner() {
        _scannerState.value = FoodScannerUiState.Idle
    }

    fun logAnalyzedMeal(analysis: FoodAnalysisResult, mealType: String, onLogged: () -> Unit = {}) {
        viewModelScope.launch {
            _isLoggingMeal.value = true
            val result = repository.logMeal(analysis, mealType, dateKey)
            _isLoggingMeal.value = false
            result.onSuccess {
                _actionMessage.value = "Logged ${analysis.foodName} (+${analysis.calories} kcal)"
                _scannerState.value = FoodScannerUiState.Idle
                onLogged()
            }.onFailure { err ->
                _actionMessage.value = err.localizedMessage ?: "Failed to log meal."
            }
        }
    }

    fun deleteMeal(mealId: String) {
        viewModelScope.launch {
            repository.deleteMeal(mealId)
                .onSuccess { _actionMessage.value = "Meal removed." }
                .onFailure { err -> _actionMessage.value = err.localizedMessage ?: "Failed to delete meal." }
        }
    }

    fun generateDailyWorkout() {
        checkAndAutoExpireOnFeatureAccess()
        val profile = (userProfileState.value as? UiState.Success)?.data
        val sub = effectiveSubscription.value
        if (!sub.canUseGymWorkouts) {
            openUpgradeModal(PlanTier.PREMIUM)
            return
        }
        if (profile == null) {
            _workoutGenState.value = WorkoutGenerationState.Error("Profile not loaded yet.")
            return
        }

        viewModelScope.launch {
            _workoutGenState.value = WorkoutGenerationState.Generating
            try {
                val generated = aiService.generateDailyWorkout(profile, _currentLanguage.value)
                val saveRes = repository.saveWorkoutRoutine(
                    dateKey = dateKey,
                    routineTitle = generated.routineTitle,
                    focusArea = generated.focusArea,
                    exercises = generated.exercises
                )
                saveRes.onSuccess {
                    _workoutGenState.value = WorkoutGenerationState.Idle
                    _actionMessage.value = "Today's personalized gym workout is ready!"
                }.onFailure { err ->
                    _workoutGenState.value = WorkoutGenerationState.Error(
                        err.localizedMessage ?: "Failed to save workout routine."
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Workout generation timed out", e)
                _workoutGenState.value = WorkoutGenerationState.Error("Workout generation timed out. Please retry.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Workout generation failed", e)
                _workoutGenState.value = WorkoutGenerationState.Error(
                    e.localizedMessage ?: "Failed to generate workout."
                )
            }
        }
    }

    fun toggleExercise(exerciseId: String, workout: WorkoutLog) {
        checkAndAutoExpireOnFeatureAccess()
        val profile = (userProfileState.value as? UiState.Success)?.data ?: return
        if (!effectiveSubscription.value.canUseGymWorkouts) {
            openUpgradeModal(PlanTier.PREMIUM)
            return
        }
        viewModelScope.launch {
            repository.toggleExerciseCompletion(
                dateKey = dateKey,
                exerciseId = exerciseId,
                currentCompletedIds = workout.completedExerciseIds,
                totalExercises = workout.totalExercises,
                currentStreak = profile.workoutStreak,
                lastWorkoutDate = profile.lastWorkoutDate
            ).onFailure { err ->
                _actionMessage.value = err.localizedMessage ?: "Failed to update workout progress."
            }
        }
    }

    fun sendTrainerMessage(question: String) {
        checkAndAutoExpireOnFeatureAccess()
        val profile = (userProfileState.value as? UiState.Success)?.data
        val sub = effectiveSubscription.value
        if (!sub.canUseTrainerChatbot) {
            openUpgradeModal(PlanTier.PREMIUM)
            return
        }
        if (profile == null) {
            _trainerError.value = "Profile not loaded yet."
            return
        }
        val trimmed = question.trim()
        if (trimmed.isEmpty() || _isTrainerResponding.value) return

        val meals = (todayMealsState.value as? UiState.Success)?.data ?: emptyList()
        val consumedToday = meals.sumOf { it.calories }
        val userMsg = TrainerChatMessage(
            id = "u_${System.currentTimeMillis()}",
            isUser = true,
            text = trimmed
        )
        val historySnapshot = _trainerMessages.value
        _trainerMessages.value = historySnapshot + userMsg
        _trainerError.value = null
        _isTrainerResponding.value = true
        _trainerStreamingText.value = ""

        viewModelScope.launch {
            try {
                val reply = aiService.streamTrainerReply(
                    historyMessages = historySnapshot,
                    userQuestion = trimmed,
                    profile = profile,
                    caloriesConsumedToday = consumedToday,
                    language = _currentLanguage.value,
                    onPartialText = { partial ->
                        _trainerStreamingText.value = partial
                    }
                )
                _trainerStreamingText.value = null
                _trainerMessages.value = _trainerMessages.value + TrainerChatMessage(
                    id = "m_${System.currentTimeMillis()}",
                    isUser = false,
                    text = reply
                )
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Trainer chat timed out", e)
                _trainerStreamingText.value = null
                _trainerError.value = "Trainer timed out. Please try again."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Trainer chat failed", e)
                _trainerStreamingText.value = null
                _trainerError.value = e.localizedMessage ?: "Trainer could not respond right now."
            } finally {
                _isTrainerResponding.value = false
            }
        }
    }

    fun generateSmartMealIdeas() {
        checkAndAutoExpireOnFeatureAccess()
        val profile = (userProfileState.value as? UiState.Success)?.data ?: return
        if (!effectiveSubscription.value.canUsePremiumInsights) {
            openUpgradeModal(PlanTier.PREMIUM)
            return
        }
        val meals = (todayMealsState.value as? UiState.Success)?.data ?: emptyList()
        val remaining = (profile.dailyCalorieGoal - meals.sumOf { it.calories }).coerceAtLeast(150)

        viewModelScope.launch {
            _smartMealIdeasState.value = UiState.Loading
            try {
                val ideas = aiService.generateSmartMealIdeas(profile, remaining, _currentLanguage.value)
                _smartMealIdeasState.value = UiState.Success(ideas)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Smart meal ideas failed", e)
                _smartMealIdeasState.value = UiState.Error(e.localizedMessage ?: "Could not generate meal ideas.")
            }
        }
    }

    private fun <T> Flow<T>.toUiStateFlow(fallbackMessage: String): Flow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, fallbackMessage, rootError)
                emit(UiState.Error(rootError.message ?: fallbackMessage))
            }

    private companion object {
        const val TAG = "EthioFitnessVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
