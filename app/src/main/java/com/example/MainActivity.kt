package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.auth.AuthScreen
import com.example.auth.signOut
import com.example.core.configureAppCheck
import com.example.data.EthioFitnessRepository
import com.example.data.GeminiFoodAndWorkoutService
import com.example.model.SubscriptionStatus
import com.example.model.UiState
import com.example.ui.EthioFitnessViewModel
import com.example.ui.components.TelebirrUpgradeModal
import com.example.ui.components.openTelegramVerificationLink
import com.example.ui.screens.AdminRootPortalScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.FoodScannerScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.ProfileAndSubscriptionScreen
import com.example.ui.screens.WorkoutsScreen
import com.example.ui.theme.EthioFitnessTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

const val ROUTE_DASHBOARD = "dashboard"
const val ROUTE_SCANNER = "scanner"
const val ROUTE_WORKOUTS = "workouts"
const val ROUTE_PROFILE = "profile"
const val ROUTE_ADMIN_ROOT_PORTAL = "/admin-root-portal"

private data class BottomNavTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val mainTabs = listOf(
    BottomNavTab(ROUTE_DASHBOARD, "Dashboard", Icons.Rounded.Dashboard, Icons.Outlined.Dashboard),
    BottomNavTab(ROUTE_SCANNER, "AI Scan", Icons.Rounded.CameraAlt, Icons.Outlined.CameraAlt),
    BottomNavTab(ROUTE_WORKOUTS, "Workouts", Icons.Rounded.FitnessCenter, Icons.Outlined.FitnessCenter),
    BottomNavTab(ROUTE_PROFILE, "Profile", Icons.Rounded.Person, Icons.Outlined.Person)
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Mandatory Step 1: Configure App Check with launch intent before any UI or ViewModels
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            EthioFitnessTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    AppNavigation()
                }
            }
        }
    }
}

@Composable
fun AppNavigation(auth: FirebaseAuth = Firebase.auth) {
    var currentUser by remember { mutableStateOf(auth.currentUser) }

    DisposableEffect(auth) {
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            currentUser = firebaseAuth.currentUser
        }
        auth.addAuthStateListener(listener)
        onDispose { auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { currentUser = auth.currentUser })
    } else {
        key(user.uid) {
            AuthenticatedEthioFitnessShell(user = user)
        }
    }
}

@Composable
private fun AuthenticatedEthioFitnessShell(user: FirebaseUser) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: EthioFitnessViewModel = viewModel(
        key = user.uid,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                val repo = EthioFitnessRepository(db)
                val aiService = GeminiFoodAndWorkoutService()
                EthioFitnessViewModel(
                    repository = repo,
                    aiService = aiService,
                    currentUserId = user.uid,
                    userEmail = user.email.orEmpty(),
                    emailVerified = user.isEmailVerified,
                    initialDisplayName = user.displayName.orEmpty()
                )
            }
        }
    )

    val profileState by viewModel.userProfileState.collectAsStateWithLifecycle()
    val mealsState by viewModel.todayMealsState.collectAsStateWithLifecycle()
    val workoutState by viewModel.todayWorkoutState.collectAsStateWithLifecycle()
    val subscriptionInfo by viewModel.effectiveSubscription.collectAsStateWithLifecycle()
    val isSuperAdmin by viewModel.isSuperAdmin.collectAsStateWithLifecycle()
    val scannerState by viewModel.scannerState.collectAsStateWithLifecycle()
    val workoutGenState by viewModel.workoutGenState.collectAsStateWithLifecycle()
    val isSavingProfile by viewModel.isSavingProfile.collectAsStateWithLifecycle()
    val isSubmittingPayment by viewModel.isSubmittingPayment.collectAsStateWithLifecycle()
    val isLoggingMeal by viewModel.isLoggingMeal.collectAsStateWithLifecycle()
    val showUpgradeModal by viewModel.showUpgradeModal.collectAsStateWithLifecycle()
    val actionMessage by viewModel.actionMessage.collectAsStateWithLifecycle()
    val adminUsersState by viewModel.adminUsersState.collectAsStateWithLifecycle()
    val adminRequestsState by viewModel.adminVerificationRequestsState.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(actionMessage) {
        val msg = actionMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearActionMessage()
        }
    }

    val performSignOut: () -> Unit = {
        signOut(credentialManager = credentialManager, scope = scope)
    }

    when (val pState = profileState) {
        is UiState.Loading -> {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator()
                    Text("Loading your EthioFitness profile...", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        is UiState.Error -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = pState.message,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.error
                    )
                    OutlinedButton(onClick = performSignOut) {
                        Text("Sign Out")
                    }
                }
            }
        }

        is UiState.Success -> {
            val profile = pState.data
            if (profile == null || !profile.onboardingCompleted) {
                // Mandatory Profile & Health Onboarding Form before entering Dashboard
                Scaffold(
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    contentWindowInsets = WindowInsets.safeDrawing
                ) { innerPadding ->
                    Box(modifier = Modifier.padding(innerPadding)) {
                        OnboardingScreen(
                            initialFullName = viewModel.initialDisplayName,
                            email = viewModel.userEmail,
                            isSaving = isSavingProfile,
                            onSubmitProfile = { fullName, phone, age, gender, weight, height, goal, activity ->
                                viewModel.saveProfile(fullName, phone, age, gender, weight, height, goal, activity)
                            },
                            onSignOut = performSignOut
                        )
                    }
                }
            } else {
                val navController = rememberNavController()
                val backStackEntry by navController.currentBackStackEntryAsState()
                val currentRoute = backStackEntry?.destination?.route ?: ROUTE_DASHBOARD
                val isOnAdminPortal = currentRoute == ROUTE_ADMIN_ROOT_PORTAL

                val navigateToTab: (String) -> Unit = { route ->
                    navController.navigate(route) {
                        popUpTo(navController.graph.findStartDestination().id) {
                            saveState = true
                        }
                        launchSingleTop = true
                        restoreState = true
                    }
                }

                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val useNavRail = maxWidth >= 600.dp

                    Scaffold(
                        snackbarHost = { SnackbarHost(snackbarHostState) },
                        contentWindowInsets = WindowInsets.safeDrawing,
                        bottomBar = {
                            if (!useNavRail && !isOnAdminPortal) {
                                NavigationBar {
                                    mainTabs.forEach { tab ->
                                        val selected = currentRoute == tab.route
                                        NavigationBarItem(
                                            selected = selected,
                                            onClick = { navigateToTab(tab.route) },
                                            icon = {
                                                Icon(
                                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                    contentDescription = tab.label
                                                )
                                            },
                                            label = { Text(tab.label) }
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
                            if (useNavRail && !isOnAdminPortal) {
                                NavigationRail(modifier = Modifier.fillMaxHeight()) {
                                    mainTabs.forEach { tab ->
                                        val selected = currentRoute == tab.route
                                        NavigationRailItem(
                                            selected = selected,
                                            onClick = { navigateToTab(tab.route) },
                                            icon = {
                                                Icon(
                                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                    contentDescription = tab.label
                                                )
                                            },
                                            label = { Text(tab.label) }
                                        )
                                    }
                                }
                            }

                            NavHost(
                                navController = navController,
                                startDestination = ROUTE_DASHBOARD,
                                modifier = Modifier.weight(1f)
                            ) {
                                composable(ROUTE_DASHBOARD) {
                                    DashboardScreen(
                                        profile = profile,
                                        subscriptionInfo = subscriptionInfo,
                                        mealsState = mealsState,
                                        isSuperAdmin = isSuperAdmin,
                                        onOpenScanner = { navigateToTab(ROUTE_SCANNER) },
                                        onOpenWorkouts = { navigateToTab(ROUTE_WORKOUTS) },
                                        onOpenUpgradeModal = { viewModel.openUpgradeModal() },
                                        onDeleteMeal = { mealId -> viewModel.deleteMeal(mealId) },
                                        onOpenAdminPortal = {
                                            if (isSuperAdmin) {
                                                navController.navigate(ROUTE_ADMIN_ROOT_PORTAL) {
                                                    launchSingleTop = true
                                                }
                                            }
                                        }
                                    )
                                }

                                composable(ROUTE_SCANNER) {
                                    FoodScannerScreen(
                                        subscriptionInfo = subscriptionInfo,
                                        scannerState = scannerState,
                                        isLoggingMeal = isLoggingMeal,
                                        onAnalyzeBitmap = { bmp -> viewModel.analyzeMealPhoto(bmp) },
                                        onResetScanner = { viewModel.resetScanner() },
                                        onLogMeal = { result, mealType ->
                                            viewModel.logAnalyzedMeal(result, mealType) {
                                                navigateToTab(ROUTE_DASHBOARD)
                                            }
                                        },
                                        onOpenUpgradeModal = { viewModel.openUpgradeModal() }
                                    )
                                }

                                composable(ROUTE_WORKOUTS) {
                                    WorkoutsScreen(
                                        profile = profile,
                                        subscriptionInfo = subscriptionInfo,
                                        workoutState = workoutState,
                                        workoutGenState = workoutGenState,
                                        onGenerateWorkout = { viewModel.generateDailyWorkout() },
                                        onToggleExercise = { exId, workout -> viewModel.toggleExercise(exId, workout) },
                                        onOpenUpgradeModal = { viewModel.openUpgradeModal() }
                                    )
                                }

                                composable(ROUTE_PROFILE) {
                                    ProfileAndSubscriptionScreen(
                                        profile = profile,
                                        subscriptionInfo = subscriptionInfo,
                                        isSuperAdmin = isSuperAdmin,
                                        isSaving = isSavingProfile,
                                        onUpdateProfile = { fullName, phone, age, gender, weight, height, goal, activity ->
                                            viewModel.saveProfile(fullName, phone, age, gender, weight, height, goal, activity)
                                        },
                                        onOpenUpgradeModal = { viewModel.openUpgradeModal() },
                                        onOpenAdminPortal = {
                                            if (isSuperAdmin) {
                                                navController.navigate(ROUTE_ADMIN_ROOT_PORTAL) {
                                                    launchSingleTop = true
                                                }
                                            }
                                        },
                                        onSignOut = performSignOut
                                    )
                                }

                                composable(ROUTE_ADMIN_ROOT_PORTAL) {
                                    AdminRootPortalScreen(
                                        isSuperAdmin = isSuperAdmin,
                                        usersState = adminUsersState,
                                        requestsState = adminRequestsState,
                                        onActivate30DayPremium = { uid, name ->
                                            viewModel.adminActivate30DayPremium(uid, name)
                                        },
                                        onRevokePremium = { uid, name ->
                                            viewModel.adminRevokePremium(uid, name)
                                        },
                                        onNavigateBack = { navController.popBackStack() },
                                        onUnauthorizedRedirect = {
                                            navController.navigate(ROUTE_DASHBOARD) {
                                                popUpTo(ROUTE_DASHBOARD) { inclusive = true }
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }

                    if (showUpgradeModal) {
                        TelebirrUpgradeModal(
                            isSubmitting = isSubmittingPayment,
                            isPendingVerification = subscriptionInfo.status == SubscriptionStatus.PENDING_VERIFICATION,
                            onDismiss = { viewModel.dismissUpgradeModal() },
                            onConfirmPaidAndVerify = {
                                viewModel.submitTelebirrVerification {
                                    openTelegramVerificationLink(context)
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}
