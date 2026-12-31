package com.example

import com.example.review.InAppReviewAndShareManager

import com.example.update.InAppUpdateController
import com.example.update.InAppUpdateHost

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.donation.findActivity
import com.example.sensor.EmfWidgetProvider
import com.example.sensor.EmfWidgetUpdateWorker
import com.example.ui.FieldTraceViewModel
import com.example.ui.components.MilestoneCelebrationDialog
import com.example.ui.components.MultiChannelDonationDialog
import com.example.ui.components.RatingDialog
import com.example.ui.components.ShareAppDialog
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.ScannerScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.screens.TracerScreen
import com.example.ui.theme.GlowCyan
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.TextMuted
import com.example.util.FirebaseAuthManager
import com.example.util.FirebaseManager
import com.example.util.FirestoreSyncWorker
import com.example.util.configureAppCheck

class MainActivity : ComponentActivity() {
    private lateinit var inAppReviewAndShareManager: InAppReviewAndShareManager

    private lateinit var inAppUpdateController: InAppUpdateController

    private val inAppUpdateLauncher = registerForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        inAppUpdateController.handleActivityResult(result.resultCode)
    }


    private var quickScanLaunchTrigger by mutableStateOf(0)
    private var launchedViaQuickScan by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        inAppReviewAndShareManager = InAppReviewAndShareManager(this).also {
            it.recordAppLaunch()
        }
        inAppUpdateController = InAppUpdateController(this).also {
            it.attach(inAppUpdateLauncher)
        }
        inAppUpdateController.checkForUpdates(manual = false, autoLaunchFlow = true)
        configureAppCheck(this, intent)
        FirebaseManager.init(this)
        FirebaseAuthManager.init(this)
        FirestoreSyncWorker.schedule(this)
        EmfWidgetUpdateWorker.schedulePeriodicUpdates(this)
        handleQuickScanIntent(intent)
        enableEdgeToEdge()
        setContent {
            InAppUpdateHost(controller = inAppUpdateController) {

            val viewModel: FieldTraceViewModel = viewModel()
            val isNightMode by viewModel.isNightMode.collectAsState()
            MyApplicationTheme(darkTheme = isNightMode) {
                MainAppFlow(
                    hostActivity = this@MainActivity,
                    skipSplashForQuickScan = launchedViaQuickScan,
                    quickScanTrigger = quickScanLaunchTrigger
                )
            }
        
            }
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleQuickScanIntent(intent)
    }

    private fun handleQuickScanIntent(intent: android.content.Intent?) {
        if (intent == null) return
        val isQuickScan = intent.action == EmfWidgetProvider.ACTION_QUICK_SCAN ||
            intent.getBooleanExtra(EmfWidgetProvider.EXTRA_QUICK_SCAN, false)
        if (isQuickScan) {
            launchedViaQuickScan = true
            quickScanLaunchTrigger++
        }
    }

    override fun onStart() {
        super.onStart()
        if (::inAppUpdateController.isInitialized) inAppUpdateController.onStart()
    }

    override fun onResume() {
        super.onResume()
        if (::inAppUpdateController.isInitialized) inAppUpdateController.resumeStalledUpdateIfNeeded()
    }

    override fun onStop() {
        if (::inAppUpdateController.isInitialized) inAppUpdateController.onStop()
        super.onStop()
    }

    override fun onDestroy() {
        if (::inAppUpdateController.isInitialized) inAppUpdateController.onDestroy()
        super.onDestroy()
    }
}

enum class FieldTraceTab {
    Scanner,
    Tracer,
    History,
    More
}

@Composable
fun MainAppFlow(
    hostActivity: Activity? = null,
    skipSplashForQuickScan: Boolean = false,
    quickScanTrigger: Int = 0
) {
    val context = LocalContext.current
    val resolvedHostActivity = remember(hostActivity, context) {
        hostActivity ?: context.findActivity()
    }
    val prefs = remember { context.getSharedPreferences("fieldtrace_prefs", Context.MODE_PRIVATE) }
    var showSplash by rememberSaveable(skipSplashForQuickScan) { mutableStateOf(!skipSplashForQuickScan) }
    var isOnboardingCompleted by rememberSaveable {
        mutableStateOf(prefs.getBoolean("onboarding_completed", false))
    }

    LaunchedEffect(quickScanTrigger) {
        if (quickScanTrigger > 0) {
            showSplash = false
            isOnboardingCompleted = true
        }
    }

    if (showSplash) {
        SplashScreen(
            onSplashFinished = { showSplash = false }
        )
    } else if (!isOnboardingCompleted && !skipSplashForQuickScan) {
        OnboardingScreen(
            onCompleteOnboarding = {
                prefs.edit().putBoolean("onboarding_completed", true).apply()
                isOnboardingCompleted = true
            }
        )
    } else {
        MainContent(
            hostActivity = resolvedHostActivity,
            quickScanTrigger = quickScanTrigger
        )
    }
}

@Composable
fun MainContent(
    hostActivity: Activity? = null,
    quickScanTrigger: Int = 0
) {
    val context = LocalContext.current
    val resolvedHostActivity = remember(hostActivity, context) {
        hostActivity ?: context.findActivity()
    }
    val viewModel: FieldTraceViewModel = viewModel()
    val donationState by viewModel.donationState.collectAsState()
    val showDonationDialog by viewModel.showDonationDialog.collectAsState()
    val showRatingDialog by viewModel.showRatingDialog.collectAsState()
    val showShareDialog by viewModel.showShareDialog.collectAsState()
    var currentTab by rememberSaveable { mutableStateOf(FieldTraceTab.Scanner) }

    LaunchedEffect(quickScanTrigger) {
        if (quickScanTrigger > 0) {
            currentTab = FieldTraceTab.Scanner
        }
    }

    LaunchedEffect(donationState.pendingAutoPrompt) {
        if (donationState.pendingAutoPrompt && !donationState.isActiveSupporter) {
            viewModel.openDonationDialog()
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val hasLoc = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (hasLoc) {
            viewModel.startLocationTracking()
        }
    }

    LaunchedEffect(Unit) {
        FirebaseAuthManager.attemptSilentSignIn(context)
        val fineGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarseGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (fineGranted || coarseGranted) {
            viewModel.startLocationTracking()
        } else {
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    BackHandler(enabled = currentTab != FieldTraceTab.Scanner) {
        currentTab = FieldTraceTab.Scanner
    }

    LaunchedEffect(currentTab) {
        FirebaseManager.logScreenView(context, currentTab.name)
    }

    val borderHairlineColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        bottomBar = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .drawBehind {
                        drawLine(
                            color = borderHairlineColor,
                            start = Offset(0f, 0f),
                            end = Offset(size.width, 0f),
                            strokeWidth = 1.dp.toPx()
                        )
                    }
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .testTag("bottom_nav_bar"),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 60.dp)
                        .widthIn(max = 840.dp),
                    horizontalArrangement = Arrangement.SpaceAround,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val scannerActive = currentTab == FieldTraceTab.Scanner
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 52.dp)
                            .clickable { currentTab = FieldTraceTab.Scanner }
                            .testTag("nav_scanner_tab")
                            .padding(vertical = 6.dp, horizontal = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .background(
                                    color = if (scannerActive) GlowCyan else Color.Transparent,
                                    shape = CircleShape
                                )
                        )
                        Spacer(modifier = Modifier.height(5.dp))
                        Icon(
                            imageVector = Icons.Default.Sensors,
                            contentDescription = stringResource(R.string.desc_tab_scanner),
                            tint = if (scannerActive) GlowCyan else TextMuted.copy(alpha = 0.55f),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = stringResource(R.string.tab_live),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = if (scannerActive) GlowCyan else TextMuted.copy(alpha = 0.65f)
                        )
                    }

                    val tracerActive = currentTab == FieldTraceTab.Tracer
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 52.dp)
                            .clickable { currentTab = FieldTraceTab.Tracer }
                            .testTag("nav_tracer_tab")
                            .padding(vertical = 6.dp, horizontal = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .background(
                                    color = if (tracerActive) GlowCyan else Color.Transparent,
                                    shape = CircleShape
                                )
                        )
                        Spacer(modifier = Modifier.height(5.dp))
                        Icon(
                            imageVector = Icons.Default.LocationOn,
                            contentDescription = stringResource(R.string.desc_tab_tracer),
                            tint = if (tracerActive) GlowCyan else TextMuted.copy(alpha = 0.55f),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = stringResource(R.string.tab_map),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = if (tracerActive) GlowCyan else TextMuted.copy(alpha = 0.65f)
                        )
                    }

                    val historyActive = currentTab == FieldTraceTab.History
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 52.dp)
                            .clickable { currentTab = FieldTraceTab.History }
                            .testTag("nav_history_tab")
                            .padding(vertical = 6.dp, horizontal = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .background(
                                    color = if (historyActive) GlowCyan else Color.Transparent,
                                    shape = CircleShape
                                )
                        )
                        Spacer(modifier = Modifier.height(5.dp))
                        Icon(
                            imageVector = Icons.Default.History,
                            contentDescription = stringResource(R.string.desc_tab_history),
                            tint = if (historyActive) GlowCyan else TextMuted.copy(alpha = 0.55f),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = stringResource(R.string.tab_vault),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = if (historyActive) GlowCyan else TextMuted.copy(alpha = 0.65f)
                        )
                    }

                    val moreActive = currentTab == FieldTraceTab.More
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 52.dp)
                            .clickable { currentTab = FieldTraceTab.More }
                            .testTag("nav_more_tab")
                            .padding(vertical = 6.dp, horizontal = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .background(
                                    color = if (moreActive) GlowCyan else Color.Transparent,
                                    shape = CircleShape
                                )
                        )
                        Spacer(modifier = Modifier.height(5.dp))
                        Icon(
                            imageVector = Icons.Default.MoreHoriz,
                            contentDescription = stringResource(R.string.desc_tab_more),
                            tint = if (moreActive) GlowCyan else TextMuted.copy(alpha = 0.55f),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = stringResource(R.string.tab_more),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = if (moreActive) GlowCyan else TextMuted.copy(alpha = 0.65f)
                        )
                    }
                }
            }
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background)
        ) {
            Crossfade(
                targetState = currentTab,
                animationSpec = tween(220),
                label = "MainTabCrossfade"
            ) { tab ->
                when (tab) {
                    FieldTraceTab.Scanner -> ScannerScreen(viewModel = viewModel)
                    FieldTraceTab.Tracer -> TracerScreen(viewModel = viewModel)
                    FieldTraceTab.History -> HistoryScreen(viewModel = viewModel)
                    FieldTraceTab.More -> SettingsScreen(
                        hostActivity = resolvedHostActivity,
                        viewModel = viewModel
                    )
                }
            }
        }
    }

    val milestone = donationState.pendingMilestoneCount
    when {
        showDonationDialog -> {
            MultiChannelDonationDialog(
                hostActivity = resolvedHostActivity,
                billingManager = viewModel.playBillingManager,
                isActiveSupporter = donationState.isActiveSupporter,
                onDismiss = { viewModel.closeDonationDialog() }
            )
        }
        milestone != null && !donationState.isActiveSupporter -> {
            MilestoneCelebrationDialog(
                milestoneCount = milestone,
                onSupportClick = { viewModel.openDonationDialog() },
                onDismiss = { viewModel.dismissMilestoneDialog() }
            )
        }
        showRatingDialog -> {
            RatingDialog(
                onDismiss = { viewModel.dismissRatingDialog() }
            )
        }
        showShareDialog -> {
            ShareAppDialog(
                onDismiss = { viewModel.dismissShareDialog() }
            )
        }
    }
}
