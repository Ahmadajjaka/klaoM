package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.core.authStateFlow
import com.example.core.configureAppCheck
import com.example.data.AppPreferences
import com.example.data.WhatsAppSupportHelper
import com.example.designsystem.CinematicSplashScreen
import com.example.designsystem.MoallemReferenceBottomBar
import com.example.designsystem.ProvideAppStrings
import com.example.designsystem.ReferenceNavTab
import com.example.designsystem.tr
import com.example.feature.admin.AdminControlPanelScreen
import com.example.feature.admin.AdminFingerprintsAutoDialog
import com.example.feature.ai.AiAssistantScreen
import com.example.feature.auth.AuthScreen
import com.example.feature.auth.signOutFromGoogle
import com.example.feature.backup.BackupAndSyncScreen
import com.example.feature.calendar.ScheduleScreen
import com.example.feature.classes.ClassesAndStudentsScreen
import com.example.feature.dashboard.DashboardScreen
import com.example.feature.documents.DocumentStudioScreen
import com.example.feature.exams.ExamLabScreen
import com.example.feature.grading.AiGradingScreen
import com.example.feature.grading.GroqOcrScannerScreen
import com.example.feature.library.LibraryScreen
import com.example.feature.models.GroqModelCenterScreen
import com.example.feature.models.LocalModelsScreen
import com.example.feature.onboarding.OnboardingScreen
import com.example.feature.onboarding.TeacherProfileScreen
import com.example.feature.reports.AnalyticsScreen
import com.example.feature.settings.SettingsScreen
import com.example.feature.subscription.ProUpgradeDialog
import com.example.feature.tools.ToolsHubScreen
import com.example.ui.theme.ChampagneGoldBright
import com.example.ui.theme.LocalMoallemColors
import com.example.ui.theme.MoallemTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

object MoallemRoutes {
    const val DASHBOARD = "dashboard"
    const val CLASSES = "classes"
    const val AI = "ai"
    const val EXAMS = "exams"
    const val TOOLS = "tools"
    const val GRADING = "grading"
    const val OCR_SCANNER = "ocr_scanner"
    const val DOCUMENTS = "documents"
    const val LIBRARY = "library"
    const val CALENDAR = "calendar"
    const val ANALYTICS = "analytics"
    const val BACKUP = "backup"
    const val MODELS = "models"
    const val CLOUD_SERVER = "cloud_server"
    const val PROFILE = "profile"
    const val SETTINGS = "settings"
    const val ADMIN_PANEL = "admin_panel"
}

private val PRIMARY_TABS = listOf(
    ReferenceNavTab(MoallemRoutes.DASHBOARD, "الرئيسية", "Home", Icons.Filled.Home, Icons.Outlined.Home),
    ReferenceNavTab(MoallemRoutes.CLASSES, "الصفوف", "Classes", Icons.Filled.Groups, Icons.Outlined.Groups),
    ReferenceNavTab(MoallemRoutes.AI, "المساعد", "Assistant", Icons.Filled.SmartToy, Icons.Outlined.SmartToy),
    ReferenceNavTab(MoallemRoutes.ANALYTICS, "التقارير", "Reports", Icons.Filled.BarChart, Icons.Outlined.BarChart),
    ReferenceNavTab(MoallemRoutes.TOOLS, "المزيد", "More", Icons.Filled.MoreHoriz, Icons.Outlined.MoreHoriz),
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        enableEdgeToEdge()

        val container = AppContainer(applicationContext)
        setContent {
            MoallemRootApp(container = container)
        }
    }
}

@Composable
private fun MoallemRootApp(container: AppContainer) {
    val prefs by container.preferences.preferences.collectAsStateWithLifecycle(initialValue = AppPreferences())
    val currentUser by remember { Firebase.auth.authStateFlow() }
        .collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)

    val darkTheme = when (prefs.themeMode) {
        "DARK" -> true
        "SYSTEM" -> isSystemInDarkTheme()
        else -> false
    }

    var splashFinished by remember { mutableStateOf(false) }
    var pinUnlocked by remember { mutableStateOf(false) }

    ProvideAppStrings(isArabic = prefs.isArabic) {
        MoallemTheme(
            darkTheme = darkTheme,
            fontScale = prefs.fontScale,
            isArabic = prefs.isArabic,
        ) {
            if (!splashFinished) {
                CinematicSplashScreen(
                    onFinished = { splashFinished = true },
                )
            } else if (prefs.pinEnabled && !pinUnlocked) {
                PinLockGate(
                    onVerify = { pin -> container.preferences.verifyPin(pin, prefs.pinHash) },
                    onUnlocked = { pinUnlocked = true },
                )
            } else if (currentUser == null) {
                AuthScreen(
                    onAuthSuccess = { /* Observed via Firebase.auth.authStateFlow() */ },
                )
            } else {
                val signedInUser = currentUser!!
                key(signedInUser.uid) {
                    val viewModel: MoallemViewModel = viewModel(
                        key = signedInUser.uid,
                        factory = MoallemViewModel.factory(container, signedInUser.uid),
                    )
                    val vmPrefs by viewModel.preferences.collectAsStateWithLifecycle()
                    val toastMessage by viewModel.toastMessage.collectAsStateWithLifecycle()
                    val isAccountBanned by viewModel.isAccountBannedForCurrentUser.collectAsStateWithLifecycle()
                    val aiConfig by viewModel.aiConfig.collectAsStateWithLifecycle()

                    if (isAccountBanned) {
                        AccountBannedScreen(
                            userEmail = signedInUser.email.orEmpty(),
                            supportContact = aiConfig.effectiveWhatsAppContact(),
                            onBlockedToast = { viewModel.showToast(it) },
                        )
                    } else if (!vmPrefs.onboardingCompleted) {
                        OnboardingScreen(
                            viewModel = viewModel,
                            onComplete = { viewModel.setOnboardingCompleted(true) },
                        )
                    } else {
                        MoallemMainShell(
                            viewModel = viewModel,
                            toastMessage = toastMessage,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AccountBannedScreen(
    userEmail: String,
    supportContact: String,
    onBlockedToast: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val ext = LocalMoallemColors.current

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Card(
            modifier = Modifier
                .widthIn(max = 440.dp)
                .fillMaxWidth()
                .testTag("account_banned_screen"),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.7f)),
            elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Block,
                    contentDescription = tr("الحساب محظور", "Account Suspended"),
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(56.dp),
                )
                Text(
                    text = tr("تم حظر هذا الحساب بالكامل", "Account Suspended"),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center,
                )
                if (userEmail.isNotBlank()) {
                    Text(
                        text = userEmail,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
                Text(
                    text = tr(
                        "تم إيقاف الوصول إلى التطبيق لهذا الحساب من قِبل الإدارة. يمكنك التواصل مع الدعم الفني عبر واتساب ($supportContact) أو تسجيل الخروج بحساب آخر.",
                        "App access for this account has been suspended by the administrator. Contact support via WhatsApp ($supportContact) or sign out.",
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                )

                Button(
                    onClick = {
                        val opened = WhatsAppSupportHelper.openWhatsAppChat(
                            context = context,
                            rawContact = supportContact,
                            message = "مرحباً، أود الاستفسار عن حالة حظر حسابي ($userEmail) في تطبيق مُعلِّم PRO.",
                        )
                        if (!opened) {
                            onBlockedToast("رابط واتساب الدعم: ${WhatsAppSupportHelper.buildWhatsAppUrl(supportContact)}")
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ext.gold, contentColor = ext.onGoldContainer),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("banned_whatsapp_contact_button"),
                ) {
                    Icon(Icons.Outlined.Chat, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(tr("التواصل مع الإدارة ($supportContact)", "Contact Admin ($supportContact)"))
                }

                OutlinedButton(
                    onClick = { signOutFromGoogle(credentialManager, scope) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("banned_sign_out_button"),
                ) {
                    Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(tr("تسجيل الخروج", "Sign Out"))
                }
            }
        }
    }
}

@Composable
private fun PinLockGate(
    onVerify: (String) -> Boolean,
    onUnlocked: () -> Unit,
) {
    val ext = LocalMoallemColors.current
    var enteredPin by remember { mutableStateOf("") }
    var wrongAttempt by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Card(
            modifier = Modifier.widthIn(max = 420.dp).fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, ext.gold.copy(alpha = 0.55f)),
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Lock,
                    contentDescription = null,
                    tint = ext.gold,
                    modifier = Modifier.size(44.dp),
                )
                Text(
                    text = tr("مُعلِّم PRO محمي برمز PIN", "MOALLEM PRO PIN Lock"),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                OutlinedTextField(
                    value = enteredPin,
                    onValueChange = {
                        if (it.length <= 6 && it.all(Char::isDigit)) {
                            enteredPin = it
                            wrongAttempt = false
                        }
                    },
                    label = { Text(tr("أدخل رمز PIN", "Enter PIN")) },
                    visualTransformation = PasswordVisualTransformation(),
                    isError = wrongAttempt,
                    supportingText = if (wrongAttempt) {
                        { Text(tr("رمز PIN غير صحيح، حاول مرة أخرى", "Incorrect PIN, please try again")) }
                    } else null,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("pin_unlock_input"),
                )
                Button(
                    onClick = {
                        if (onVerify(enteredPin)) {
                            onUnlocked()
                        } else {
                            wrongAttempt = true
                            enteredPin = ""
                        }
                    },
                    enabled = enteredPin.length >= 4,
                    modifier = Modifier.fillMaxWidth().height(50.dp).testTag("pin_unlock_button"),
                ) {
                    Text(tr("فتح التطبيق", "Unlock App"))
                }
            }
        }
    }
}

@Composable
private fun MoallemMainShell(
    viewModel: MoallemViewModel,
    toastMessage: String?,
) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: MoallemRoutes.DASHBOARD
    val ext = LocalMoallemColors.current

    val proUpgradeReason by viewModel.proUpgradeReason.collectAsStateWithLifecycle()
    val aiConfig by viewModel.aiConfig.collectAsStateWithLifecycle()
    val userEntitlement by viewModel.userEntitlement.collectAsStateWithLifecycle()
    val isAdmin by viewModel.isAdmin.collectAsStateWithLifecycle()
    val showAdminFingerprintsDialog by viewModel.showAdminFingerprintsDialog.collectAsStateWithLifecycle()
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()

    var pendingVoicePrompt by remember { mutableStateOf("") }
    var pendingVoiceCategory by remember { mutableStateOf("LESSON_PREP") }

    LaunchedEffect(toastMessage) {
        if (!toastMessage.isNullOrBlank()) {
            snackbarHostState.showSnackbar(toastMessage, duration = SnackbarDuration.Short)
            viewModel.consumeToast()
        }
    }

    val topTabRoutes = remember { PRIMARY_TABS.map { it.route }.toSet() }
    val isTopTab = currentRoute in topTabRoutes

    fun navigateTo(route: String) {
        if (route in topTabRoutes) {
            navController.navigate(route) {
                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        } else {
            navController.navigate(route) {
                launchSingleTop = true
            }
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!useRail && isTopTab) {
                    MoallemReferenceBottomBar(
                        tabs = PRIMARY_TABS,
                        currentRoute = currentRoute,
                        onSelectTab = { navigateTo(it) },
                    )
                }
            },
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = ext.navContainer,
                        contentColor = Color.White,
                        windowInsets = WindowInsets.systemBars,
                    ) {
                        Spacer(Modifier.height(12.dp))
                        PRIMARY_TABS.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTo(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tr(tab.labelAr, tab.labelEn),
                                    )
                                },
                                label = { Text(tr(tab.labelAr, tab.labelEn), maxLines = 1) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = ChampagneGoldBright,
                                    selectedTextColor = ChampagneGoldBright,
                                    indicatorColor = ChampagneGoldBright.copy(alpha = 0.16f),
                                    unselectedIconColor = Color(0xFFC5D0E0),
                                    unselectedTextColor = Color(0xFFC5D0E0),
                                ),
                                modifier = Modifier.testTag("rail_tab_${tab.route}"),
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = MoallemRoutes.DASHBOARD,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                ) {
                    composable(MoallemRoutes.DASHBOARD) {
                        DashboardScreen(
                            viewModel = viewModel,
                            onNavigateRoute = { navigateTo(it) },
                            onVoiceAskAi = { category, prompt ->
                                pendingVoiceCategory = category
                                pendingVoicePrompt = prompt
                                navigateTo(MoallemRoutes.AI)
                            },
                        )
                    }
                    composable(MoallemRoutes.CLASSES) {
                        ClassesAndStudentsScreen(viewModel = viewModel)
                    }
                    composable(MoallemRoutes.AI) {
                        AiAssistantScreen(
                            viewModel = viewModel,
                            initialPrompt = pendingVoicePrompt,
                            initialCategory = pendingVoiceCategory,
                            onOpenDocuments = { navigateTo(MoallemRoutes.DOCUMENTS) },
                            onOpenLocalModels = { navigateTo(MoallemRoutes.MODELS) },
                            onOpenGroqModels = { navigateTo(MoallemRoutes.CLOUD_SERVER) },
                            onOpenOcrScanner = { navigateTo(MoallemRoutes.OCR_SCANNER) },
                        )
                        LaunchedEffect(pendingVoicePrompt) {
                            if (pendingVoicePrompt.isNotBlank()) {
                                pendingVoicePrompt = ""
                            }
                        }
                    }
                    composable(MoallemRoutes.ANALYTICS) {
                        AnalyticsScreen(
                            viewModel = viewModel,
                            onBack = null,
                            onOpenClasses = { navigateTo(MoallemRoutes.CLASSES) },
                            onOpenCalendar = { navigateTo(MoallemRoutes.CALENDAR) },
                        )
                    }
                    composable(MoallemRoutes.EXAMS) {
                        ExamLabScreen(
                            viewModel = viewModel,
                            onOpenAiGrading = { navigateTo(MoallemRoutes.GRADING) },
                            onOpenGroqModels = { navigateTo(MoallemRoutes.CLOUD_SERVER) },
                        )
                    }
                    composable(MoallemRoutes.TOOLS) {
                        ToolsHubScreen(
                            viewModel = viewModel,
                            onNavigateRoute = { navigateTo(it) },
                        )
                    }
                    composable(MoallemRoutes.GRADING) {
                        AiGradingScreen(
                            viewModel = viewModel,
                            onBack = { navController.popBackStack() },
                        )
                    }
                    composable(MoallemRoutes.OCR_SCANNER) {
                        GroqOcrScannerScreen(
                            viewModel = viewModel,
                            onBack = { navController.popBackStack() },
                            onOpenDocuments = { navigateTo(MoallemRoutes.DOCUMENTS) },
                        )
                    }
                    composable(MoallemRoutes.DOCUMENTS) {
                        DocumentStudioScreen(
                            viewModel = viewModel,
                            onBack = { navController.popBackStack() },
                        )
                    }
                    composable(MoallemRoutes.LIBRARY) {
                        LibraryScreen(
                            viewModel = viewModel,
                            onBack = { navController.popBackStack() },
                            onOpenDocuments = { navigateTo(MoallemRoutes.DOCUMENTS) },
                        )
                    }
                    composable(MoallemRoutes.CALENDAR) {
                        ScheduleScreen(
                            viewModel = viewModel,
                            onBack = { navController.popBackStack() },
                        )
                    }
                    composable(MoallemRoutes.BACKUP) {
                        BackupAndSyncScreen(
                            viewModel = viewModel,
                            onBack = { navController.popBackStack() },
                        )
                    }
                    composable(MoallemRoutes.MODELS) {
                        LocalModelsScreen(
                            viewModel = viewModel,
                            onBack = { navController.popBackStack() },
                        )
                    }
                    composable(MoallemRoutes.CLOUD_SERVER) {
                        GroqModelCenterScreen(
                            viewModel = viewModel,
                            onBack = { navController.popBackStack() },
                            onOpenLocalModels = { navigateTo(MoallemRoutes.MODELS) },
                        )
                    }
                    composable(MoallemRoutes.PROFILE) {
                        TeacherProfileScreen(
                            viewModel = viewModel,
                            onBack = { navController.popBackStack() },
                        )
                    }
                    composable(MoallemRoutes.SETTINGS) {
                        SettingsScreen(
                            viewModel = viewModel,
                            onBack = { navController.popBackStack() },
                            onOpenLocalModels = { navigateTo(MoallemRoutes.MODELS) },
                            onOpenGroqModels = { navigateTo(MoallemRoutes.CLOUD_SERVER) },
                            onOpenAdminPanel = { navigateTo(MoallemRoutes.ADMIN_PANEL) },
                        )
                    }
                    composable(MoallemRoutes.ADMIN_PANEL) {
                        AdminControlPanelScreen(
                            viewModel = viewModel,
                            onBack = { navController.popBackStack() },
                        )
                    }
                }
            }
        }

        if (proUpgradeReason != null) {
            ProUpgradeDialog(
                reasonMessage = proUpgradeReason.orEmpty(),
                aiConfig = aiConfig,
                entitlement = userEntitlement,
                isAdmin = isAdmin,
                onSubmitUpgradeRequest = { note -> viewModel.submitProUpgradeRequest(note) },
                onDismiss = { viewModel.dismissProUpgradeSheet() },
            )
        }

        if (isAdmin && showAdminFingerprintsDialog) {
            AdminFingerprintsAutoDialog(
                autoShowOnAdminLogin = prefs.showAdminFingerprintsOnLogin,
                onToggleAutoShowOnAdminLogin = { viewModel.setShowAdminFingerprintsOnLogin(it) },
                onOpenAdminPanel = { navigateTo(MoallemRoutes.ADMIN_PANEL) },
                onFeedbackMessage = { viewModel.showToast(it) },
                onDismiss = { viewModel.dismissAdminFingerprintsDialog() },
            )
        }
    }
}
