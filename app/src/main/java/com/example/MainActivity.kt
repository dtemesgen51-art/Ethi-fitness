package com.example

import android.app.Application
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.auth.AuthScreen
import com.example.auth.signOut
import com.example.core.AppLanguage
import com.example.core.EthioStrings
import com.example.core.LanguagePreferences
import com.example.core.configureAppCheck
import com.example.data.EthioFitnessRepository
import com.example.data.GeminiFoodAndWorkoutService
import com.example.model.EffectiveSubscriptionInfo
import com.example.model.PlanTier
import com.example.model.SubscriptionStatus
import com.example.model.UiState
import com.example.model.UserProfile
import com.example.ui.EthioFitnessViewModel
import com.example.ui.components.AppTopBrandBar
import com.example.ui.components.TelebirrUpgradeModal
import com.example.ui.components.TrainerChatModal
import com.example.ui.components.openTelegramVerificationLink
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.FoodScannerScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.ProfileAndSubscriptionScreen
import com.example.ui.screens.WorkoutsScreen
import com.example.ui.theme.EthioFitnessTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth

const val ROUTE_DASHBOARD = "dashboard"
const val ROUTE_SCANNER = "scanner"
const val ROUTE_WORKOUTS = "workouts"
const val ROUTE_PROFILE = "profile"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check before any Compose UI or ViewModel instantiation
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            EthioFitnessTheme {
                AppNavigation()
            }
        }
    }
}

@Composable
fun AppNavigation() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    var guestLanguage by remember { mutableStateOf(LanguagePreferences.loadLanguage(context)) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        val strings = EthioStrings.forLanguage(guestLanguage)
        AuthScreen(
            currentLanguage = guestLanguage,
            strings = strings,
            onLanguageSelected = { lang ->
                guestLanguage = lang
                LanguagePreferences.saveLanguage(context, lang)
            },
            onAuthSuccess = {
                currentUser = Firebase.auth.currentUser
            }
        )
    } else {
        val uid = user.uid
        key(uid) {
            val app = context.applicationContext as Application
            val viewModel: EthioFitnessViewModel = viewModel(
                key = uid,
                factory = viewModelFactory {
                    initializer {
                        EthioFitnessViewModel(
                            application = app,
                            repository = EthioFitnessRepository(app),
                            aiService = GeminiFoodAndWorkoutService(),
                            currentUserId = uid,
                            userEmail = user.email.orEmpty(),
                            initialDisplayName = user.displayName.orEmpty()
                        )
                    }
                }
            )

            AuthenticatedAppRoot(
                viewModel = viewModel,
                onSignOut = {
                    signOut(
                        credentialManager = credentialManager,
                        scope = scope,
                        onSignOutComplete = {
                            currentUser = null
                        }
                    )
                }
            )
        }
    }
}

@Composable
private fun AuthenticatedAppRoot(
    viewModel: EthioFitnessViewModel,
    onSignOut: () -> Unit
) {
    val profileState by viewModel.userProfileState.collectAsStateWithLifecycle()
    val subscriptionInfo by viewModel.effectiveSubscription.collectAsStateWithLifecycle()
    val currentLanguage by viewModel.currentLanguage.collectAsStateWithLifecycle()
    val isSavingProfile by viewModel.isSavingProfile.collectAsStateWithLifecycle()
    val actionMessage by viewModel.actionMessage.collectAsStateWithLifecycle()
    val strings = EthioStrings.forLanguage(currentLanguage)

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(actionMessage) {
        actionMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearActionMessage()
        }
    }

    when (val state = profileState) {
        is UiState.Loading -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        }
        is UiState.Error -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.errorContainer
                    ) {
                        Text(
                            text = state.message,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.padding(18.dp)
                        )
                    }
                    Button(
                        onClick = onSignOut,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("error_sign_out_button")
                    ) {
                        Text(text = strings.signOut)
                    }
                }
            }
        }
        is UiState.Success -> {
            val profile = state.data
            if (profile == null || !profile.onboardingCompleted) {
                OnboardingScreen(
                    initialFullName = viewModel.initialDisplayName,
                    email = viewModel.userEmail,
                    currentLanguage = currentLanguage,
                    strings = strings,
                    isSaving = isSavingProfile,
                    onLanguageSelected = { viewModel.setLanguage(it) },
                    onSubmitProfile = { fullName, phone, age, gender, weight, height, goal, activity, lang ->
                        viewModel.saveProfile(
                            fullName = fullName,
                            phoneNumber = phone,
                            age = age,
                            gender = gender,
                            weightKg = weight,
                            heightCm = height,
                            fitnessGoal = goal,
                            activityLevel = activity,
                            preferredLanguage = lang
                        )
                    },
                    onSignOut = onSignOut
                )
            } else {
                EthioFitnessMainShell(
                    viewModel = viewModel,
                    profile = profile,
                    subscriptionInfo = subscriptionInfo,
                    currentLanguage = currentLanguage,
                    snackbarHostState = snackbarHostState,
                    onSignOut = onSignOut
                )
            }
        }
    }
}

private data class NavTabItem(
    val route: String,
    val label: String,
    val icon: ImageVector,
    val testTag: String
)

@Composable
private fun EthioFitnessMainShell(
    viewModel: EthioFitnessViewModel,
    profile: UserProfile,
    subscriptionInfo: EffectiveSubscriptionInfo,
    currentLanguage: AppLanguage,
    snackbarHostState: SnackbarHostState,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: ROUTE_DASHBOARD
    val strings = EthioStrings.forLanguage(currentLanguage)

    val mealsState by viewModel.todayMealsState.collectAsStateWithLifecycle()
    val recentMealsState by viewModel.recentMealsState.collectAsStateWithLifecycle()
    val workoutState by viewModel.todayWorkoutState.collectAsStateWithLifecycle()
    val recentWorkoutsState by viewModel.recentWorkoutsState.collectAsStateWithLifecycle()
    val scannerState by viewModel.scannerState.collectAsStateWithLifecycle()
    val workoutGenState by viewModel.workoutGenState.collectAsStateWithLifecycle()
    val smartMealIdeasState by viewModel.smartMealIdeasState.collectAsStateWithLifecycle()
    val isSavingProfile by viewModel.isSavingProfile.collectAsStateWithLifecycle()
    val isLoggingMeal by viewModel.isLoggingMeal.collectAsStateWithLifecycle()
    val isSubmittingPayment by viewModel.isSubmittingPayment.collectAsStateWithLifecycle()
    val showUpgradeModal by viewModel.showUpgradeModal.collectAsStateWithLifecycle()
    val preselectedPlanTier by viewModel.preselectedPlanTier.collectAsStateWithLifecycle()
    val showTrainerChat by viewModel.showTrainerChat.collectAsStateWithLifecycle()
    val trainerMessages by viewModel.trainerMessages.collectAsStateWithLifecycle()
    val trainerStreamingText by viewModel.trainerStreamingText.collectAsStateWithLifecycle()
    val isTrainerResponding by viewModel.isTrainerResponding.collectAsStateWithLifecycle()
    val trainerError by viewModel.trainerError.collectAsStateWithLifecycle()

    LaunchedEffect(currentRoute) {
        viewModel.checkAndAutoExpireOnFeatureAccess()
    }

    val navItems = listOf(
        NavTabItem(ROUTE_DASHBOARD, strings.navHome, Icons.Rounded.Home, "nav_home"),
        NavTabItem(ROUTE_SCANNER, strings.navScan, Icons.Rounded.CameraAlt, "nav_scan"),
        NavTabItem(ROUTE_WORKOUTS, strings.navWorkouts, Icons.Rounded.FitnessCenter, "nav_workouts"),
        NavTabItem(ROUTE_PROFILE, strings.navProfile, Icons.Rounded.Person, "nav_profile")
    )

    fun navigateTo(route: String) {
        navController.navigate(route) {
            popUpTo(ROUTE_DASHBOARD) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                AppTopBrandBar(
                    currentLanguage = currentLanguage,
                    onLanguageSelected = { viewModel.setLanguage(it) },
                    modifier = Modifier.statusBarsPadding(),
                    trailingContent = {
                        Surface(
                            onClick = { viewModel.openUpgradeModal() },
                            shape = RoundedCornerShape(50),
                            color = if (subscriptionInfo.isPaidActive && subscriptionInfo.planTier == PlanTier.PREMIUM) {
                                MaterialTheme.colorScheme.secondary
                            } else if (subscriptionInfo.isPaidActive) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                Color(0xFF2B3036)
                            }
                        ) {
                            Text(
                                text = when {
                                    subscriptionInfo.isPaidActive && subscriptionInfo.planTier == PlanTier.PREMIUM -> "PRO"
                                    subscriptionInfo.isPaidActive && subscriptionInfo.planTier == PlanTier.ECONOMY -> "ECO"
                                    subscriptionInfo.status == SubscriptionStatus.PENDING_VERIFICATION -> "..."
                                    else -> "FREE"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = if (subscriptionInfo.isPaidActive && subscriptionInfo.planTier == PlanTier.PREMIUM) {
                                    Color(0xFF1F1300)
                                } else {
                                    Color.White
                                },
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                )
            },
            floatingActionButton = {
                ExtendedFloatingActionButton(
                    onClick = { viewModel.openTrainerChat() },
                    containerColor = if (subscriptionInfo.canUseTrainerChatbot) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.secondary
                    },
                    contentColor = if (subscriptionInfo.canUseTrainerChatbot) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        Color(0xFF1F1300)
                    },
                    modifier = Modifier.testTag("trainer_fab")
                ) {
                    Icon(
                        imageVector = if (subscriptionInfo.canUseTrainerChatbot) {
                            Icons.Rounded.AutoAwesome
                        } else {
                            Icons.Rounded.Lock
                        },
                        contentDescription = strings.trainerFab,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(strings.trainerFab, fontWeight = FontWeight.Bold)
                }
            },
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                        navItems.forEach { item ->
                            NavigationBarItem(
                                selected = currentRoute == item.route,
                                onClick = { navigateTo(item.route) },
                                icon = { Icon(item.icon, contentDescription = item.label) },
                                label = { Text(item.label, maxLines = 1) },
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail) {
                    NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                        navItems.forEach { item ->
                            NavigationRailItem(
                                selected = currentRoute == item.route,
                                onClick = { navigateTo(item.route) },
                                icon = { Icon(item.icon, contentDescription = item.label) },
                                label = { Text(item.label) },
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    NavHost(
                        navController = navController,
                        startDestination = ROUTE_DASHBOARD
                    ) {
                        composable(ROUTE_DASHBOARD) {
                            DashboardScreen(
                                strings = strings,
                                profile = profile,
                                subscriptionInfo = subscriptionInfo,
                                mealsState = mealsState,
                                recentMealsState = recentMealsState,
                                recentWorkoutsState = recentWorkoutsState,
                                smartMealIdeasState = smartMealIdeasState,
                                onOpenScanner = { navigateTo(ROUTE_SCANNER) },
                                onOpenWorkouts = { navigateTo(ROUTE_WORKOUTS) },
                                onOpenTrainer = { viewModel.openTrainerChat() },
                                onOpenUpgradeModal = { tier -> viewModel.openUpgradeModal(tier) },
                                onAddWaterGlass = { viewModel.addWaterGlass() },
                                onGenerateMealIdeas = { viewModel.generateSmartMealIdeas() },
                                onDeleteMeal = { mealId -> viewModel.deleteMeal(mealId) },
                                onNotifyMessage = { msg -> viewModel.showActionMessage(msg) }
                            )
                        }
                        composable(ROUTE_SCANNER) {
                            BackHandler { navigateTo(ROUTE_DASHBOARD) }
                            FoodScannerScreen(
                                strings = strings,
                                subscriptionInfo = subscriptionInfo,
                                scannerState = scannerState,
                                isLoggingMeal = isLoggingMeal,
                                onAnalyzeBitmap = { bitmap -> viewModel.analyzeMealPhoto(bitmap) },
                                onResetScanner = { viewModel.resetScanner() },
                                onLogMeal = { result, mealType ->
                                    viewModel.logAnalyzedMeal(result, mealType) {
                                        navigateTo(ROUTE_DASHBOARD)
                                    }
                                },
                                onOpenUpgradeModal = { tier -> viewModel.openUpgradeModal(tier) }
                            )
                        }
                        composable(ROUTE_WORKOUTS) {
                            BackHandler { navigateTo(ROUTE_DASHBOARD) }
                            WorkoutsScreen(
                                strings = strings,
                                profile = profile,
                                subscriptionInfo = subscriptionInfo,
                                workoutState = workoutState,
                                recentMealsState = recentMealsState,
                                recentWorkoutsState = recentWorkoutsState,
                                workoutGenState = workoutGenState,
                                onGenerateWorkout = { viewModel.generateDailyWorkout() },
                                onToggleExercise = { exId, workout -> viewModel.toggleExercise(exId, workout) },
                                onOpenUpgradeModal = { viewModel.openUpgradeModal(PlanTier.PREMIUM) },
                                onNotifyMessage = { msg -> viewModel.showActionMessage(msg) }
                            )
                        }
                        composable(ROUTE_PROFILE) {
                            BackHandler { navigateTo(ROUTE_DASHBOARD) }
                            ProfileAndSubscriptionScreen(
                                strings = strings,
                                currentLanguage = currentLanguage,
                                profile = profile,
                                subscriptionInfo = subscriptionInfo,
                                isSaving = isSavingProfile,
                                onLanguageSelected = { viewModel.setLanguage(it) },
                                onUpdateProfile = { fullName, phone, age, gender, weight, height, goal, activity, lang ->
                                    viewModel.saveProfile(
                                        fullName = fullName,
                                        phoneNumber = phone,
                                        age = age,
                                        gender = gender,
                                        weightKg = weight,
                                        heightCm = height,
                                        fitnessGoal = goal,
                                        activityLevel = activity,
                                        preferredLanguage = lang
                                    )
                                },
                                onOpenUpgradeModal = { tier -> viewModel.openUpgradeModal(tier) },
                                onSignOut = onSignOut
                            )
                        }
                    }
                }
            }
        }
    }

    if (showUpgradeModal) {
        TelebirrUpgradeModal(
            strings = strings,
            initialSelectedTier = preselectedPlanTier,
            isSubmitting = isSubmittingPayment,
            isPendingVerification = subscriptionInfo.status == SubscriptionStatus.PENDING_VERIFICATION,
            onDismiss = { viewModel.dismissUpgradeModal() },
            onConfirmPaidAndVerify = { chosenTier ->
                viewModel.submitTelebirrVerification(chosenTier) {
                    openTelegramVerificationLink(context)
                }
            }
        )
    }

    if (showTrainerChat) {
        TrainerChatModal(
            strings = strings,
            subscriptionInfo = subscriptionInfo,
            messages = trainerMessages,
            streamingText = trainerStreamingText,
            isResponding = isTrainerResponding,
            errorMessage = trainerError,
            onSendMessage = { viewModel.sendTrainerMessage(it) },
            onUpgradeToPremium = { viewModel.openUpgradeModal(PlanTier.PREMIUM) },
            onDismiss = { viewModel.dismissTrainerChat() }
        )
    }
}
