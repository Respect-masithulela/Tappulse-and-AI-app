package com.example

import android.Manifest
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.service.AutoTapAccessibilityService
import com.example.service.FloatingBubbleService
import com.example.ui.TapPulseScreen
import com.example.ui.TapPulseViewModel
import com.example.ui.components.AccessibilityDisclosureDialog
import com.example.ui.components.TargetAppPickerDialog
import com.example.ui.theme.TapPulseTheme
import com.example.util.AppShareHelper
import com.example.util.InstalledAppsLoader
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val viewModel: TapPulseViewModel by viewModels()
    private var showDisclosureState = mutableStateOf(false)
    private var showAppPickerState = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleIncomingIntent(intent)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.Transparent.toArgb()),
            navigationBarStyle = SystemBarStyle.dark(Color.Transparent.toArgb()),
        )

        setContent {
            TapPulseTheme(darkTheme = true) {
                val engineState by viewModel.engineState.collectAsStateWithLifecycle()
                val testPadState by viewModel.testPadState.collectAsStateWithLifecycle()
                val installedApps by viewModel.installedApps.collectAsStateWithLifecycle()
                val isLoadingApps by viewModel.isLoadingApps.collectAsStateWithLifecycle()
                val snackbarHostState = remember { SnackbarHostState() }
                val coroutineScope = rememberCoroutineScope()
                val showDisclosure by showDisclosureState
                val showAppPicker by showAppPickerState
                var isSharingApp by remember { mutableStateOf(false) }

                val notificationLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission(),
                ) {
                    viewModel.refreshPermissions()
                }

                val lifecycleOwner = LocalLifecycleOwner.current
                DisposableEffect(lifecycleOwner) {
                    val observer = LifecycleEventObserver { _, event ->
                        if (event == Lifecycle.Event.ON_RESUME) {
                            viewModel.refreshPermissions()
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose {
                        lifecycleOwner.lifecycle.removeObserver(observer)
                    }
                }

                TapPulseScreen(
                    state = engineState,
                    padState = testPadState,
                    isSharingApp = isSharingApp,
                    snackbarHostState = snackbarHostState,
                    onShowBubble = {
                        if (!Settings.canDrawOverlays(this@MainActivity)) {
                            openOverlaySettings()
                        } else {
                            FloatingBubbleService.start(this@MainActivity)
                        }
                    },
                    onHideBubble = {
                        FloatingBubbleService.stop(this@MainActivity)
                    },
                    onStopTapping = {
                        AutoTapAccessibilityService.stopTapping()
                    },
                    onShareApp = {
                        if (isSharingApp) return@TapPulseScreen
                        isSharingApp = true
                        coroutineScope.launch {
                            val result = AppShareHelper.shareAppApk(this@MainActivity)
                            isSharingApp = false
                            result.onFailure { error ->
                                snackbarHostState.showSnackbar(
                                    error.message ?: "Could not prepare TapPulse APK to share.",
                                )
                            }
                        }
                    },
                    onRequestOverlay = {
                        openOverlaySettings()
                    },
                    onRequestAccessibility = {
                        showDisclosureState.value = true
                    },
                    onOpenAccessibilityDirect = {
                        openAccessibilitySettings()
                    },
                    onOpenAppInfo = {
                        openAppInfoSettings()
                    },
                    onRequestNotifications = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    },
                    onNotificationsOnboardingHandled = viewModel::markNotificationsOnboardingHandled,
                    onOpenTargetAppPicker = {
                        viewModel.loadInstalledApps()
                        showAppPickerState.value = true
                    },
                    onClearTargetApp = viewModel::clearTargetApp,
                    onLaunchTargetApp = { pkg ->
                        val launchIntent = InstalledAppsLoader.getLaunchIntent(this@MainActivity, pkg)
                        if (launchIntent != null) {
                            startActivity(launchIntent)
                        } else {
                            coroutineScope.launch {
                                snackbarHostState.showSnackbar("Could not open selected app.")
                            }
                        }
                    },
                    onDismissStopNotice = viewModel::dismissStopNotice,
                    onAddSpot = viewModel::addSpot,
                    onSelectSpot = viewModel::selectSpot,
                    onRemoveSpot = viewModel::removeSpot,
                    onSpotEnabledChanged = viewModel::setSpotEnabled,
                    onSpotRangeChanged = viewModel::setSpotTpsRange,
                    onSpotMinTpsChanged = viewModel::setSpotMinTps,
                    onSpotMaxTpsChanged = viewModel::setSpotMaxTps,
                    onSpotPositionChanged = viewModel::setSpotPosition,
                    onPersistSpots = viewModel::persistSpots,
                    onShowTargetDotChanged = viewModel::setShowTargetWhileTapping,
                    onPickWithCrosshair = {
                        if (!Settings.canDrawOverlays(this@MainActivity)) {
                            openOverlaySettings()
                        } else {
                            FloatingBubbleService.startPicking(this@MainActivity)
                        }
                    },
                    onTimerEnabledChanged = viewModel::setTimerEnabled,
                    onRunDurationChanged = viewModel::setRunDurationMinutes,
                    onRestDurationChanged = viewModel::setRestDurationMinutes,
                    onTestPadTap = viewModel::registerTestPadTap,
                    onResetTestPad = viewModel::resetTestPad,
                )

                if (showDisclosure) {
                    AccessibilityDisclosureDialog(
                        onAccept = {
                            showDisclosureState.value = false
                            openAccessibilitySettings()
                        },
                        onDecline = {
                            showDisclosureState.value = false
                        },
                    )
                }

                if (showAppPicker) {
                    TargetAppPickerDialog(
                        selectedPackage = engineState.targetAppPackage,
                        apps = installedApps,
                        isLoading = isLoadingApps,
                        onSelectAnyApp = viewModel::clearTargetApp,
                        onSelectApp = viewModel::setTargetApp,
                        onDismiss = { showAppPickerState.value = false },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_SHOW_DISCLOSURE, false) == true) {
            showDisclosureState.value = true
            intent.removeExtra(EXTRA_SHOW_DISCLOSURE)
        }
        if (intent?.getBooleanExtra(EXTRA_OPEN_APP_PICKER, false) == true) {
            viewModel.loadInstalledApps()
            showAppPickerState.value = true
            intent.removeExtra(EXTRA_OPEN_APP_PICKER)
        }
    }

    private fun openOverlaySettings() {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:$packageName"),
        )
        startActivity(intent)
    }

    private fun openAccessibilitySettings() {
        val componentName = ComponentName(
            packageName,
            AutoTapAccessibilityService::class.java.name,
        ).flattenToString()
        val args = Bundle().apply {
            putString(":settings:fragment_args_key", componentName)
        }
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            putExtra(":settings:fragment_args_key", componentName)
            putExtra(":settings:show_fragment_args", args)
        }
        runCatching { startActivity(intent) }
            .onFailure { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
    }

    private fun openAppInfoSettings() {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:$packageName"),
        )
        startActivity(intent)
    }

    companion object {
        const val EXTRA_SHOW_DISCLOSURE = "com.example.extra.SHOW_DISCLOSURE"
        const val EXTRA_OPEN_APP_PICKER = "com.example.extra.OPEN_APP_PICKER"
    }
}
