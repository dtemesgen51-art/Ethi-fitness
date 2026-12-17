package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.LocalHospital
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.EthioFitnessRules
import com.example.core.EthioStrings
import com.example.core.LocalizedStrings
import com.example.model.EffectiveSubscriptionInfo
import com.example.model.EthioReminderAlarm
import com.example.model.GeneratedDailyMealPlan
import com.example.model.MealBudgetTier
import com.example.model.MealLog
import com.example.model.PlanTier
import com.example.model.ReminderCategory
import com.example.model.SubscriptionStatus
import com.example.model.UiState
import com.example.model.UserProfile
import com.example.model.WorkoutLog
import com.example.ui.components.DailyMealPlanCard
import com.example.ui.components.TimeMakerAlarmsSection
import com.example.ui.components.WeeklyReportCard
import kotlin.math.roundToInt

private data class EthioMealGuideItem(
    val name: String,
    val portion: String,
    val kcal: Int,
    val proteinG: Int
)

private val ethiopianCalorieGuide = listOf(
    EthioMealGuideItem("Injera + Shiro Wat", "1 Injera + 1.5 cups", 520, 18),
    EthioMealGuideItem("Beef Tibs + Injera", "180g lean tibs", 450, 32),
    EthioMealGuideItem("Beyaynetu Platter", "Mixed lentils & greens", 580, 21),
    EthioMealGuideItem("Doro Wat + 1 Egg", "1 drumstick + sauce", 680, 34),
    EthioMealGuideItem("Lean Kitfo + Ayib", "160g + cottage cheese", 610, 36)
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DashboardScreen(
    strings: LocalizedStrings,
    profile: UserProfile,
    subscriptionInfo: EffectiveSubscriptionInfo,
    mealsState: UiState<List<MealLog>>,
    recentMealsState: UiState<List<MealLog>>,
    recentWorkoutsState: UiState<List<WorkoutLog>>,
    smartMealIdeasState: UiState<String>?,
    dailyMealPlanState: UiState<GeneratedDailyMealPlan>?,
    alarms: List<EthioReminderAlarm>,
    onOpenScanner: () -> Unit,
    onOpenWorkouts: () -> Unit,
    onOpenTrainer: () -> Unit,
    onOpenUpgradeModal: (PlanTier) -> Unit,
    onOpenMedicalModal: () -> Unit,
    onSelectGoalAndMuscle: (String, String?) -> Unit,
    onAddWaterGlass: () -> Unit,
    onGenerateMealPlan: (MealBudgetTier) -> Unit,
    onGenerateMealIdeas: () -> Unit,
    onToggleAlarm: (Int) -> Unit,
    onAddAlarm: (ReminderCategory, String, Int, Int) -> Unit,
    onDeleteAlarm: (Int) -> Unit,
    onDeleteMeal: (String) -> Unit,
    onNotifyMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val todayKey = EthioFitnessRules.todayDateKey()
    val todayMeals = (mealsState as? UiState.Success)?.data ?: emptyList()
    val recentMeals = (recentMealsState as? UiState.Success)?.data ?: emptyList()
    val recentWorkouts = (recentWorkoutsState as? UiState.Success)?.data ?: emptyList()

    val consumedCalories = todayMeals.sumOf { it.calories }
    val remainingCalories = (profile.dailyCalorieGoal - consumedCalories).coerceAtLeast(0)
    val proteinTotal = todayMeals.sumOf { it.proteinGrams }.roundToInt()
    val carbsTotal = todayMeals.sumOf { it.carbsGrams }.roundToInt()
    val fatsTotal = todayMeals.sumOf { it.fatsGrams }.roundToInt()
    val fiberTotal = todayMeals.sumOf { it.fiberGrams }.roundToInt()
    val glassesToday = if (profile.waterDateKey == todayKey) profile.waterGlassesToday.coerceAtLeast(0) else 0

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
            // Greeting + Tier Badge
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${strings.greetingPrefix}, ${profile.fullName.substringBefore(" ").ifBlank { "Athlete" }}",
                            style = MaterialTheme.typography.headlineLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val muscleNote = if (profile.fitnessGoal == "Muscle Gain" && !profile.targetMuscleGroup.isNullOrBlank()) {
                            " (${profile.targetMuscleGroup})"
                        } else ""
                        Text(
                            text = "${EthioStrings.goalDisplay(profile.fitnessGoal, strings)}$muscleNote • ${profile.dailyCalorieGoal} kcal",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TierStatusPill(subscriptionInfo = subscriptionInfo)
                }
            }

            // Quick Goal & Muscle Focus + Medical Button Row
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = strings.goalLabel,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                            OutlinedButton(
                                onClick = onOpenMedicalModal,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("dashboard_medical_button")
                            ) {
                                Icon(Icons.Rounded.LocalHospital, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(strings.medicalTitle, maxLines = 1)
                            }
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            EthioFitnessRules.GOAL_OPTIONS.forEach { goal ->
                                FilterChip(
                                    selected = profile.fitnessGoal.equals(goal, ignoreCase = true),
                                    onClick = {
                                        val muscle = if (goal == "Muscle Gain") {
                                            profile.targetMuscleGroup ?: "Abs"
                                        } else {
                                            null
                                        }
                                        onSelectGoalAndMuscle(goal, muscle)
                                    },
                                    label = { Text(EthioStrings.goalDisplay(goal, strings)) },
                                    modifier = Modifier.testTag("dash_goal_${goal.lowercase().replace(" ", "_")}")
                                )
                            }
                        }

                        if (profile.fitnessGoal.equals("Muscle Gain", ignoreCase = true)) {
                            Text(
                                text = strings.targetMuscleLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                EthioFitnessRules.TARGET_MUSCLE_OPTIONS.forEach { muscle ->
                                    FilterChip(
                                        selected = profile.targetMuscleGroup.equals(muscle, ignoreCase = true),
                                        onClick = { onSelectGoalAndMuscle("Muscle Gain", muscle) },
                                        label = { Text(muscle) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Subscription Status Banner (when not active Premium)
            if (!subscriptionInfo.isPaidActive || subscriptionInfo.planTier == PlanTier.ECONOMY) {
                item {
                    val bannerTitle = when {
                        subscriptionInfo.status == SubscriptionStatus.PENDING_VERIFICATION -> strings.pendingBannerTitle
                        subscriptionInfo.status == SubscriptionStatus.EXPIRED -> strings.expiredBannerTitle
                        subscriptionInfo.planTier == PlanTier.ECONOMY -> "${strings.economyTierTitle} (${subscriptionInfo.daysRemaining}d)"
                        else -> strings.freeBannerTitle
                    }
                    val bannerDesc = when {
                        subscriptionInfo.status == SubscriptionStatus.PENDING_VERIFICATION -> strings.pendingBannerDesc
                        subscriptionInfo.status == SubscriptionStatus.EXPIRED -> strings.expiredBannerDesc
                        subscriptionInfo.planTier == PlanTier.ECONOMY ->
                            "Scans: ${subscriptionInfo.scansRemainingToday}/${subscriptionInfo.dailyScanLimit} • Trainer AI: ${subscriptionInfo.chatRemainingToday}/${subscriptionInfo.dailyChatLimit} msgs left today. Upgrade to Premium for Meal Plans, Gym & Video Courses."
                        else -> strings.freeBannerDesc
                    }
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.6f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = bannerTitle,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                                Text(
                                    text = bannerDesc,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.88f)
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            Button(
                                onClick = {
                                    onOpenUpgradeModal(PlanTier.PREMIUM)
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.secondary,
                                    contentColor = Color(0xFF1F1300)
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("dashboard_upgrade_button")
                            ) {
                                Text(strings.upgradeNow, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            // Calorie Ring + Macros + Streak Card
            item {
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            CalorieRingIndicator(
                                consumed = consumedCalories,
                                goal = profile.dailyCalorieGoal,
                                modifier = Modifier.size(124.dp)
                            )
                            Spacer(Modifier.width(16.dp))
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                MetricLine(strings.dailyCalorieGoalLabel, "${profile.dailyCalorieGoal} kcal")
                                MetricLine(strings.consumedLabel, "$consumedCalories kcal", MaterialTheme.colorScheme.primary)
                                MetricLine(strings.remainingLabel, "$remainingCalories kcal")
                                Surface(
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    shape = RoundedCornerShape(50)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.LocalFireDepartment,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.secondary,
                                            modifier = Modifier.size(16.dp)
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

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MacroChip(strings.proteinLabel, "${proteinTotal}g", Modifier.weight(1f))
                            MacroChip(strings.carbsLabel, "${carbsTotal}g", Modifier.weight(1f))
                            MacroChip(strings.fatsLabel, "${fatsTotal}g", Modifier.weight(1f))
                            MacroChip(strings.fiberLabel, "${fiberTotal}g", Modifier.weight(1f))
                        }
                    }
                }
            }

            // Daily Hydration Tracker (Available on all tiers)
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.WaterDrop,
                                    contentDescription = strings.hydrationTitle,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Column {
                                    Text(strings.hydrationTitle, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        text = "$glassesToday / 8 ${strings.glassesUnit}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            OutlinedButton(
                                onClick = onAddWaterGlass,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("add_water_glass_button")
                            ) {
                                Text(strings.addGlassBtn)
                            }
                        }
                        LinearProgressIndicator(
                            progress = { (glassesToday / 8f).coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                            strokeCap = StrokeCap.Round
                        )
                    }
                }
            }

            // 3 Quick Actions (Scanner / Gym & Video Workouts / Trainer AI)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(strings.quickActionsTitle, style = MaterialTheme.typography.titleLarge)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        QuickActionCard(
                            icon = Icons.Rounded.CameraAlt,
                            title = strings.scannerCardTitle,
                            subtitle = when {
                                subscriptionInfo.canUseUnlimitedScans -> strings.unlimitedScans
                                subscriptionInfo.canUseFoodScanner -> "${subscriptionInfo.scansRemainingToday}/${subscriptionInfo.dailyScanLimit}"
                                else -> "Economy / Premium"
                            },
                            unlocked = subscriptionInfo.canUseFoodScanner,
                            onClick = onOpenScanner,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("quick_action_scanner")
                        )
                        QuickActionCard(
                            icon = Icons.Rounded.FitnessCenter,
                            title = strings.workoutsCardTitle,
                            subtitle = if (subscriptionInfo.canUseGymWorkouts) "Active" else "Premium Only",
                            unlocked = subscriptionInfo.canUseGymWorkouts,
                            onClick = onOpenWorkouts,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("quick_action_workouts")
                        )
                        QuickActionCard(
                            icon = Icons.Rounded.AutoAwesome,
                            title = strings.trainerCardTitle,
                            subtitle = when {
                                subscriptionInfo.canUseUnlimitedChatbot -> "Unlimited AI"
                                subscriptionInfo.canUseTrainerChatbot -> "${subscriptionInfo.chatRemainingToday}/${subscriptionInfo.dailyChatLimit} msgs"
                                else -> "Economy / Premium"
                            },
                            unlocked = subscriptionInfo.canUseTrainerChatbot,
                            onClick = onOpenTrainer,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("quick_action_trainer")
                        )
                    }
                }
            }

            // Daily Meal Plan & Preparation by Gram (with Budget Tier & Medical adaptation)
            item {
                DailyMealPlanCard(
                    strings = strings,
                    profile = profile,
                    subscriptionInfo = subscriptionInfo,
                    mealPlanState = dailyMealPlanState,
                    onGenerateMealPlan = onGenerateMealPlan,
                    onOpenMedicalModal = onOpenMedicalModal,
                    onOpenUpgradePremium = { onOpenUpgradeModal(PlanTier.PREMIUM) }
                )
            }

            // Time Maker (Alarms for Water, Exercise, Meals & Medicine)
            item {
                TimeMakerAlarmsSection(
                    strings = strings,
                    alarms = alarms,
                    onToggleAlarm = onToggleAlarm,
                    onAddAlarm = onAddAlarm,
                    onDeleteAlarm = onDeleteAlarm
                )
            }

            // Ethiopian Meal Quick Guide
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(strings.ethioGuideTitle, style = MaterialTheme.typography.titleLarge)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(ethiopianCalorieGuide) { item ->
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                                modifier = Modifier.width(172.dp)
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = item.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = item.portion,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${item.kcal} kcal • ${item.proteinG}g P",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Exclusive Premium Section: 7-Day Analytics, AI Meal Ideas, Share Daily Summary
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(
                        1.dp,
                        if (subscriptionInfo.canUsePremiumInsights) {
                            MaterialTheme.colorScheme.secondary.copy(alpha = 0.6f)
                        } else {
                            MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                        }
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = if (subscriptionInfo.canUsePremiumInsights) {
                                        Icons.Rounded.WorkspacePremium
                                    } else {
                                        Icons.Rounded.Lock
                                    },
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary
                                )
                                Text(strings.premiumInsightsTitle, style = MaterialTheme.typography.titleLarge)
                            }
                        }

                        if (!subscriptionInfo.canUsePremiumInsights) {
                            Text(
                                text = "Unlock 7-day calorie analytics, AI meal prep suggestions, and daily progress sharing on the Premium Plan.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(
                                onClick = { onOpenUpgradeModal(PlanTier.PREMIUM) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.secondary,
                                    contentColor = Color(0xFF1F1300)
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                            ) {
                                Text(strings.choosePremium, fontWeight = FontWeight.Bold)
                            }
                        } else {
                            val daysTracked = recentMeals.map { it.dateKey }.distinct().size.coerceAtLeast(1)
                            val avgKcal = if (recentMeals.isEmpty()) 0 else recentMeals.sumOf { it.calories } / daysTracked

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                MacroChip(strings.avgDailyKcal, "$avgKcal kcal", Modifier.weight(1f))
                                MacroChip(strings.meals7Days, "${recentMeals.size}", Modifier.weight(1f))
                            }

                            when (smartMealIdeasState) {
                                is UiState.Loading -> {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                        Text("Generating meal ideas...", style = MaterialTheme.typography.bodyMedium)
                                    }
                                }
                                is UiState.Success -> {
                                    Surface(
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp)) {
                                            Text(
                                                text = strings.smartMealIdeasTitle,
                                                style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            Spacer(Modifier.height(4.dp))
                                            Text(
                                                text = smartMealIdeasState.data,
                                                style = MaterialTheme.typography.bodyMedium
                                            )
                                        }
                                    }
                                }
                                is UiState.Error -> {
                                    Text(
                                        text = smartMealIdeasState.message,
                                        color = MaterialTheme.colorScheme.error,
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                }
                                null -> Unit
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = onGenerateMealIdeas,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                ) {
                                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(strings.generateMealIdeasBtn, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                OutlinedButton(
                                    onClick = {
                                        val summary = "EthioFitness Daily Summary (${profile.fullName})\n" +
                                            "Calories: $consumedCalories / ${profile.dailyCalorieGoal} kcal\n" +
                                            "Macros: ${proteinTotal}g P • ${carbsTotal}g C • ${fatsTotal}g F\n" +
                                            "Hydration: $glassesToday / 8 glasses\n" +
                                            "Workout Streak: ${profile.workoutStreak} days"
                                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_TEXT, summary)
                                        }
                                        context.startActivity(Intent.createChooser(shareIntent, strings.shareSummaryBtn))
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Icon(Icons.Rounded.Share, contentDescription = strings.shareSummaryBtn, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }

            // Weekly Calorie & Workout Summary Report Export (All tiers)
            item {
                WeeklyReportCard(
                    strings = strings,
                    profile = profile,
                    recentMeals = recentMeals,
                    recentWorkouts = recentWorkouts,
                    onNotifyMessage = onNotifyMessage
                )
            }

            // Today's Meals Log
            item {
                Text(strings.todaysMealsTitle, style = MaterialTheme.typography.titleLarge)
            }

            when (mealsState) {
                is UiState.Loading -> {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    }
                }
                is UiState.Error -> {
                    item {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text(
                                text = mealsState.message,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp)
                            )
                        }
                    }
                }
                is UiState.Success -> {
                    if (todayMeals.isEmpty()) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(18.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Restaurant,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = strings.noMealsYet,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    } else {
                        items(todayMeals, key = { it.id }) { meal ->
                            MealLogCard(
                                meal = meal,
                                showMicronutrients = subscriptionInfo.canUseFullNutrientGramBreakdown,
                                onDelete = { onDeleteMeal(meal.id) }
                            )
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(76.dp)) }
        }
    }
}

@Composable
private fun TierStatusPill(subscriptionInfo: EffectiveSubscriptionInfo) {
    val label = when {
        subscriptionInfo.status == SubscriptionStatus.ACTIVE && subscriptionInfo.planTier == PlanTier.PREMIUM ->
            "PREMIUM • ${subscriptionInfo.daysRemaining}d"
        subscriptionInfo.status == SubscriptionStatus.ACTIVE && subscriptionInfo.planTier == PlanTier.ECONOMY ->
            "ECONOMY • ${subscriptionInfo.daysRemaining}d"
        subscriptionInfo.status == SubscriptionStatus.PENDING_VERIFICATION -> "PENDING"
        subscriptionInfo.status == SubscriptionStatus.EXPIRED -> "EXPIRED"
        else -> "FREE"
    }
    val containerColor = when {
        subscriptionInfo.status == SubscriptionStatus.ACTIVE && subscriptionInfo.planTier == PlanTier.PREMIUM ->
            MaterialTheme.colorScheme.secondaryContainer
        subscriptionInfo.status == SubscriptionStatus.ACTIVE && subscriptionInfo.planTier == PlanTier.ECONOMY ->
            MaterialTheme.colorScheme.primaryContainer
        subscriptionInfo.status == SubscriptionStatus.EXPIRED -> MaterialTheme.colorScheme.errorContainer
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val textColor = when {
        subscriptionInfo.status == SubscriptionStatus.ACTIVE && subscriptionInfo.planTier == PlanTier.PREMIUM ->
            MaterialTheme.colorScheme.onSecondaryContainer
        subscriptionInfo.status == SubscriptionStatus.ACTIVE && subscriptionInfo.planTier == PlanTier.ECONOMY ->
            MaterialTheme.colorScheme.onPrimaryContainer
        subscriptionInfo.status == SubscriptionStatus.EXPIRED -> MaterialTheme.colorScheme.onErrorContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        color = containerColor,
        shape = RoundedCornerShape(50)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = textColor,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun CalorieRingIndicator(
    consumed: Int,
    goal: Int,
    modifier: Modifier = Modifier
) {
    val safeGoal = goal.coerceAtLeast(1)
    val sweepFraction = (consumed.toFloat() / safeGoal.toFloat()).coerceIn(0f, 1f)
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val progressColor = if (consumed > safeGoal) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokeWidth = 12.dp.toPx()
            drawArc(
                color = trackColor,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )
            drawArc(
                color = progressColor,
                startAngle = -90f,
                sweepAngle = 360f * sweepFraction,
                useCenter = false,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "$consumed",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                text = "kcal",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun MetricLine(
    label: String,
    value: String,
    valueColor: Color = MaterialTheme.colorScheme.onSurface
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = valueColor)
    }
}

@Composable
private fun MacroChip(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
    }
}

@Composable
private fun QuickActionCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    unlocked: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (unlocked) MaterialTheme.colorScheme.primary.copy(alpha = 0.4f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
        ),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = if (unlocked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp)
                )
                if (!unlocked) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = "Locked",
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelMedium,
                color = if (unlocked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun MealLogCard(
    meal: MealLog,
    showMicronutrients: Boolean,
    onDelete: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(meal.foodName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    text = "${meal.mealType} • ${meal.portionSize}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "${meal.calories} kcal • ${meal.proteinGrams.roundToInt()}g P • ${meal.carbsGrams.roundToInt()}g C • ${meal.fatsGrams.roundToInt()}g F",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                if (showMicronutrients) {
                    val detailText = meal.mineralsDetail.ifBlank { meal.micronutrients }
                    if (detailText.isNotBlank()) {
                        Text(
                            text = "Sugar: ${meal.sugarGrams.roundToInt()}g • Na: ${meal.sodiumMg.roundToInt()}mg • $detailText",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Delete meal",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
