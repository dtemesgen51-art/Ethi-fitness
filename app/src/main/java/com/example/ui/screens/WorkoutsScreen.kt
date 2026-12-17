package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.EthioStrings
import com.example.core.LocalizedStrings
import com.example.model.EffectiveSubscriptionInfo
import com.example.model.ExerciseItem
import com.example.model.MealLog
import com.example.model.PlanTier
import com.example.model.SubscriptionStatus
import com.example.model.UiState
import com.example.model.UserProfile
import com.example.model.VideoWorkoutCourse
import com.example.model.WorkoutLog
import com.example.ui.WorkoutGenerationState
import com.example.ui.components.VideoTrainingCoursesSection
import com.example.ui.components.WeeklyReportCard
import kotlinx.coroutines.delay

@Composable
fun WorkoutsScreen(
    strings: LocalizedStrings,
    profile: UserProfile,
    subscriptionInfo: EffectiveSubscriptionInfo,
    workoutState: UiState<WorkoutLog?>,
    recentMealsState: UiState<List<MealLog>>,
    recentWorkoutsState: UiState<List<WorkoutLog>>,
    workoutGenState: WorkoutGenerationState,
    sportClipGuideState: UiState<Pair<String, String>>?,
    onSelectGoalAndMuscle: (String, String?) -> Unit,
    onGenerateSportClip: (VideoWorkoutCourse) -> Unit,
    onGenerateWorkout: () -> Unit,
    onToggleExercise: (String, WorkoutLog) -> Unit,
    onOpenUpgradeModal: () -> Unit,
    onNotifyMessage: (String) -> Unit
) {
    val recentMeals = (recentMealsState as? UiState.Success)?.data ?: emptyList()
    val recentWorkouts = (recentWorkoutsState as? UiState.Success)?.data ?: emptyList()
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings.workoutsTitle,
                            style = MaterialTheme.typography.headlineLarge
                        )
                        val muscleNote = if (profile.fitnessGoal == "Muscle Gain" && !profile.targetMuscleGroup.isNullOrBlank()) {
                            " (${profile.targetMuscleGroup})"
                        } else ""
                        Text(
                            text = "${EthioStrings.goalDisplay(profile.fitnessGoal, strings)}$muscleNote • ${profile.weightKg.toInt()}kg / ${profile.heightCm.toInt()}cm",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(50)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.LocalFireDepartment,
                                contentDescription = strings.dayWorkoutStreak,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "${profile.workoutStreak} ${strings.dayWorkoutStreak}",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }
            }

            if (!subscriptionInfo.canUseGymWorkouts) {
                item {
                    val lockedDesc = when {
                        subscriptionInfo.status == SubscriptionStatus.PENDING_VERIFICATION ->
                            strings.pendingBannerDesc
                        subscriptionInfo.planTier == PlanTier.ECONOMY ->
                            strings.premiumOnlyWorkoutsEconomyDesc
                        else ->
                            strings.premiumOnlyWorkoutsFreeDesc
                    }
                    PremiumFeatureLockedCard(
                        title = strings.premiumOnlyWorkoutsTitle,
                        description = lockedDesc,
                        imageResId = R.drawable.img_workout_hero,
                        isPending = subscriptionInfo.status == SubscriptionStatus.PENDING_VERIFICATION,
                        ctaLabel = if (subscriptionInfo.status == SubscriptionStatus.PENDING_VERIFICATION) {
                            strings.viewPlans
                        } else {
                            strings.choosePremium
                        },
                        onUpgradeClick = onOpenUpgradeModal
                    )
                }
            } else {
                // Hero banner + generator trigger (Premium Only)
                item {
                    Card(
                        shape = RoundedCornerShape(24.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(150.dp)
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.img_workout_hero),
                                    contentDescription = "EthioFitness Gym Workout Banner",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            Brush.verticalGradient(
                                                colors = listOf(Color.Transparent, Color(0xCC121212))
                                            )
                                        )
                                )
                                Text(
                                    text = EthioStrings.goalDisplay(profile.fitnessGoal, strings),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = Color.White,
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .padding(16.dp)
                                )
                            }

                            val isGenerating = workoutGenState is WorkoutGenerationState.Generating
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val currentWorkout = (workoutState as? UiState.Success)?.data
                                Button(
                                    onClick = onGenerateWorkout,
                                    enabled = !isGenerating,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("generate_workout_button")
                                ) {
                                    if (isGenerating) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(20.dp),
                                            color = MaterialTheme.colorScheme.onPrimary,
                                            strokeWidth = 2.dp
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(strings.generatingWorkout)
                                    } else {
                                        Icon(
                                            imageVector = if (currentWorkout == null) Icons.Rounded.AutoAwesome else Icons.Rounded.Refresh,
                                            contentDescription = null
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            if (currentWorkout == null) strings.generateWorkoutBtn
                                            else strings.regenerateWorkoutBtn
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 3D & Approved YouTube Video Training Courses + Goal/Muscle Picker + AI Sport Clip
                item {
                    VideoTrainingCoursesSection(
                        strings = strings,
                        currentGoal = profile.fitnessGoal,
                        selectedMuscle = profile.targetMuscleGroup,
                        sportClipGuideState = sportClipGuideState,
                        onSelectGoalAndMuscle = onSelectGoalAndMuscle,
                        onGenerateSportClip = onGenerateSportClip
                    )
                }

                if (workoutGenState is WorkoutGenerationState.Error) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.errorContainer
                        ) {
                            Text(
                                text = workoutGenState.message,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp)
                            )
                        }
                    }
                }

                when (workoutState) {
                    is UiState.Loading -> {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator()
                            }
                        }
                    }
                    is UiState.Error -> {
                        item {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.errorContainer
                            ) {
                                Text(
                                    text = workoutState.message,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp)
                                )
                            }
                        }
                    }
                    is UiState.Success -> {
                        val workout = workoutState.data
                        if (workout == null) {
                            item {
                                Surface(
                                    shape = RoundedCornerShape(20.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(24.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.FitnessCenter,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(36.dp)
                                        )
                                        Text(
                                            text = strings.generateWorkoutBtn,
                                            style = MaterialTheme.typography.titleMedium
                                        )
                                    }
                                }
                            }
                        } else {
                            item {
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = if (workout.completed) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant
                                    }
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(16.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = workout.routineTitle,
                                                style = MaterialTheme.typography.titleLarge
                                            )
                                            Text(
                                                text = "${workout.focusArea} • ${workout.completedExerciseIds.size}/${workout.totalExercises}",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        if (workout.completed) {
                                            Icon(
                                                imageVector = Icons.Rounded.CheckCircle,
                                                contentDescription = "Workout Completed",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(32.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            val exercises = workout.parsedExercises()
                            items(exercises, key = { it.id }) { exercise ->
                                val isDone = exercise.id in workout.completedExerciseIds
                                ExerciseCard(
                                    strings = strings,
                                    exercise = exercise,
                                    isDone = isDone,
                                    onToggleDone = { onToggleExercise(exercise.id, workout) }
                                )
                            }
                        }
                    }
                }
            }

            item {
                WeeklyReportCard(
                    strings = strings,
                    profile = profile,
                    recentMeals = recentMeals,
                    recentWorkouts = recentWorkouts,
                    onNotifyMessage = onNotifyMessage
                )
            }

            item { Spacer(Modifier.height(72.dp)) }
        }
    }
}

@Composable
private fun ExerciseCard(
    strings: LocalizedStrings,
    exercise: ExerciseItem,
    isDone: Boolean,
    onToggleDone: () -> Unit
) {
    var timerRunning by remember(exercise.id) { mutableStateOf(false) }
    var remainingSeconds by remember(exercise.id) { mutableIntStateOf(exercise.restSeconds) }

    LaunchedEffect(timerRunning, remainingSeconds) {
        if (timerRunning && remainingSeconds > 0) {
            delay(1000L)
            remainingSeconds -= 1
        } else if (timerRunning && remainingSeconds == 0) {
            timerRunning = false
            remainingSeconds = exercise.restSeconds
        }
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isDone) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        border = if (isDone) BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)) else null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = exercise.name,
                        style = MaterialTheme.typography.titleMedium,
                        textDecoration = if (isDone) TextDecoration.LineThrough else TextDecoration.None
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(50)
                        ) {
                            Text(
                                text = exercise.targetMuscle,
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                        Text(
                            text = "${exercise.sets} sets × ${exercise.reps}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Checkbox(
                    checked = isDone,
                    onCheckedChange = { onToggleDone() },
                    modifier = Modifier.testTag("exercise_checkbox_${exercise.id}")
                )
            }

            OutlinedButton(
                onClick = {
                    if (timerRunning) {
                        timerRunning = false
                        remainingSeconds = exercise.restSeconds
                    } else {
                        remainingSeconds = exercise.restSeconds
                        timerRunning = true
                    }
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.height(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Timer,
                    contentDescription = strings.restTimerStart,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (timerRunning) {
                        "${strings.restingSeconds}: ${remainingSeconds}s"
                    } else {
                        "${strings.restTimerStart} (${exercise.restSeconds}s)"
                    }
                )
            }
        }
    }
}
