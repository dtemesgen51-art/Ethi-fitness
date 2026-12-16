package com.example.ui

import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.EthioFitnessRules
import com.example.data.EthioFitnessRepository
import com.example.data.GeminiFoodAndWorkoutService
import com.example.model.EffectiveSubscriptionInfo
import com.example.model.FoodAnalysisResult
import com.example.model.MealLog
import com.example.model.SubscriptionStatus
import com.example.model.UiState
import com.example.model.UserProfile
import com.example.model.VerificationRequest
import com.example.model.WorkoutLog
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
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
    private val repository: EthioFitnessRepository,
    private val aiService: GeminiFoodAndWorkoutService,
    val currentUserId: String,
    val userEmail: String,
    private val emailVerified: Boolean,
    val initialDisplayName: String
) : ViewModel() {

    private val dateKey: String = EthioFitnessRules.todayDateKey()

    private val _isSuperAdmin = MutableStateFlow(
        userEmail == EthioFitnessRules.SUPER_ADMIN_EMAIL && emailVerified
    )
    val isSuperAdmin: StateFlow<Boolean> = _isSuperAdmin.asStateFlow()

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

    init {
        viewModelScope.launch {
            val verifiedAdmin = repository.checkIsSuperAdmin(currentUserId, userEmail, emailVerified)
            _isSuperAdmin.value = verifiedAdmin
        }
    }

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

    val todayWorkoutState: StateFlow<UiState<WorkoutLog?>> =
        repository.observeTodayWorkout(currentUserId, dateKey)
            .toUiStateFlow("Failed to load today's workout")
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
            status = SubscriptionStatus.FREE,
            isPremiumActive = false,
            daysRemaining = 0,
            isExpiredByDate = false
        )
    )

    // Admin-only streams: only active when isSuperAdmin == true
    val adminUsersState: StateFlow<UiState<List<UserProfile>>> = _isSuperAdmin
        .flatMapLatest { admin ->
            if (!admin) {
                flowOf(UiState.Error("Restricted: Super-Admin access required."))
            } else {
                repository.observeAllUsersForAdmin().toUiStateFlow("Failed to load registered users")
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val adminVerificationRequestsState: StateFlow<UiState<List<VerificationRequest>>> = _isSuperAdmin
        .flatMapLatest { admin ->
            if (!admin) {
                flowOf(UiState.Success(emptyList()))
            } else {
                repository.observeAllVerificationRequestsForAdmin().toUiStateFlow("Failed to load requests")
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Success(emptyList())
        )

    fun openUpgradeModal() {
        _showUpgradeModal.value = true
    }

    fun dismissUpgradeModal() {
        _showUpgradeModal.value = false
    }

    fun clearActionMessage() {
        _actionMessage.value = null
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
        onSuccess: () -> Unit = {}
    ) {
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
                activityLevel = activityLevel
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

    fun submitTelebirrVerification(onRedirectToTelegram: () -> Unit) {
        val profile = (userProfileState.value as? UiState.Success)?.data
        if (profile == null) {
            _actionMessage.value = "Complete your profile first before upgrading."
            return
        }
        viewModelScope.launch {
            _isSubmittingPayment.value = true
            val result = repository.submitTelebirrVerification(profile)
            _isSubmittingPayment.value = false
            result.onSuccess {
                _showUpgradeModal.value = false
                _actionMessage.value = "Status set to pending verification. Send your Telebirr screenshot on Telegram."
                onRedirectToTelegram()
            }.onFailure { err ->
                _actionMessage.value = err.localizedMessage ?: "Could not submit verification request."
            }
        }
    }

    fun analyzeMealPhoto(bitmap: Bitmap) {
        val profile = (userProfileState.value as? UiState.Success)?.data
        val sub = effectiveSubscription.value
        if (!sub.isPremiumActive) {
            _showUpgradeModal.value = true
            return
        }
        if (profile == null) {
            _scannerState.value = FoodScannerUiState.Error("Profile not loaded yet.", bitmap)
            return
        }

        viewModelScope.launch {
            _scannerState.value = FoodScannerUiState.Analyzing(bitmap)
            try {
                val result = aiService.analyzeMealImage(bitmap, profile)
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
        val profile = (userProfileState.value as? UiState.Success)?.data
        val sub = effectiveSubscription.value
        if (!sub.isPremiumActive) {
            _showUpgradeModal.value = true
            return
        }
        if (profile == null) {
            _workoutGenState.value = WorkoutGenerationState.Error("Profile not loaded yet.")
            return
        }

        viewModelScope.launch {
            _workoutGenState.value = WorkoutGenerationState.Generating
            try {
                val generated = aiService.generateDailyWorkout(profile)
                val saveRes = repository.saveWorkoutRoutine(
                    dateKey = dateKey,
                    routineTitle = generated.routineTitle,
                    focusArea = generated.focusArea,
                    exercises = generated.exercises
                )
                saveRes.onSuccess {
                    _workoutGenState.value = WorkoutGenerationState.Idle
                    _actionMessage.value = "Today's personalized workout is ready!"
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
        val profile = (userProfileState.value as? UiState.Success)?.data ?: return
        if (!effectiveSubscription.value.isPremiumActive) {
            _showUpgradeModal.value = true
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

    fun adminActivate30DayPremium(targetUserId: String, userName: String) {
        if (!_isSuperAdmin.value) return
        viewModelScope.launch {
            repository.activate30DayPremium(targetUserId)
                .onSuccess { _actionMessage.value = "Activated 30-Day Premium for $userName." }
                .onFailure { err -> _actionMessage.value = err.localizedMessage ?: "Activation failed." }
        }
    }

    fun adminRevokePremium(targetUserId: String, userName: String) {
        if (!_isSuperAdmin.value) return
        viewModelScope.launch {
            repository.revokePremiumPlan(targetUserId)
                .onSuccess { _actionMessage.value = "Revoked & locked plan for $userName." }
                .onFailure { err -> _actionMessage.value = err.localizedMessage ?: "Revocation failed." }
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
