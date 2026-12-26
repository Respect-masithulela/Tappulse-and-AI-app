package com.example.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.TapRuntimeState
import com.example.ui.components.HeroStatusCard
import com.example.ui.components.PermissionOnboardingScreen
import com.example.ui.components.PermissionOnboardingStep
import com.example.ui.components.SettingsScreen
import com.example.ui.components.TapConfigSection
import com.example.ui.components.TargetAppSection
import com.example.ui.components.pendingOnboardingSteps

private enum class RootDestination {
    ONBOARDING,
    HOME,
    SETTINGS,
}

@Composable
fun TapPulseScreen(
    state: TapRuntimeState,
    padState: TestPadState,
    isSharingApp: Boolean,
    snackbarHostState: SnackbarHostState,
    onShowBubble: () -> Unit,
    onHideBubble: () -> Unit,
    onStopTapping: () -> Unit,
    onShareApp: () -> Unit,
    onRequestOverlay: () -> Unit,
    onRequestAccessibility: () -> Unit,
    onOpenAccessibilityDirect: () -> Unit,
    onOpenAppInfo: () -> Unit,
    onRequestNotifications: () -> Unit,
    onNotificationsOnboardingHandled: () -> Unit,
    onOpenTargetAppPicker: () -> Unit,
    onClearTargetApp: () -> Unit,
    onLaunchTargetApp: (String) -> Unit,
    onDismissStopNotice: () -> Unit,
    onAddSpot: () -> Unit,
    onSelectSpot: (Int) -> Unit,
    onRemoveSpot: (Int) -> Unit,
    onSpotEnabledChanged: (Int, Boolean) -> Unit,
    onSpotRangeChanged: (spotId: Int, minTps: Int, maxTps: Int) -> Unit,
    onSpotMinTpsChanged: (spotId: Int, minTps: Int) -> Unit,
    onSpotMaxTpsChanged: (spotId: Int, maxTps: Int) -> Unit,
    onSpotPositionChanged: (spotId: Int, x: Int, y: Int, persist: Boolean) -> Unit,
    onPersistSpots: () -> Unit,
    onShowTargetDotChanged: (Boolean) -> Unit,
    onPickWithCrosshair: () -> Unit,
    onTimerEnabledChanged: (Boolean) -> Unit,
    onRunDurationChanged: (Int) -> Unit,
    onRestDurationChanged: (Int) -> Unit,
    onTestPadTap: (xFraction: Float, yFraction: Float) -> Unit,
    onResetTestPad: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var skippedOverlayThisSession by rememberSaveable { mutableStateOf(false) }
    var skippedAccessibilityThisSession by rememberSaveable { mutableStateOf(false) }
    var initialTotalSteps by rememberSaveable { mutableIntStateOf(0) }

    val allPendingSteps = pendingOnboardingSteps(
        state = state,
        notificationsHandled = state.notificationsOnboardingHandled,
    )
    val visibleSteps = allPendingSteps.filterNot { step ->
        (step == PermissionOnboardingStep.OVERLAY && skippedOverlayThisSession) ||
            (step == PermissionOnboardingStep.ACCESSIBILITY && skippedAccessibilityThisSession)
    }

    if (visibleSteps.isNotEmpty() && initialTotalSteps < visibleSteps.size) {
        initialTotalSteps = visibleSteps.size
    }

    val destination = when {
        visibleSteps.isNotEmpty() -> RootDestination.ONBOARDING
        showSettings -> RootDestination.SETTINGS
        else -> RootDestination.HOME
    }

    val reopenOnboarding: () -> Unit = {
        skippedOverlayThisSession = false
        skippedAccessibilityThisSession = false
        initialTotalSteps = allPendingSteps.size.coerceAtLeast(1)
    }

    AnimatedContent(
        targetState = destination,
        transitionSpec = {
            if (targetState == RootDestination.SETTINGS) {
                (slideInHorizontally { it / 3 } + fadeIn()) togetherWith
                    (slideOutHorizontally { -it / 4 } + fadeOut())
            } else if (initialState == RootDestination.SETTINGS) {
                (slideInHorizontally { -it / 4 } + fadeIn()) togetherWith
                    (slideOutHorizontally { it / 3 } + fadeOut())
            } else {
                fadeIn() togetherWith fadeOut()
            }
        },
        label = "root_screen_transition",
        modifier = modifier.fillMaxSize(),
    ) { target ->
        when (target) {
            RootDestination.ONBOARDING -> {
                val currentStep = visibleSteps.firstOrNull() ?: return@AnimatedContent
                val total = initialTotalSteps.coerceAtLeast(visibleSteps.size)
                val stepNum = (total - visibleSteps.size + 1).coerceIn(1, total)
                PermissionOnboardingScreen(
                    step = currentStep,
                    stepNumber = stepNum,
                    totalSteps = total,
                    onRequestOverlay = onRequestOverlay,
                    onAgreeAndEnableAccessibility = onOpenAccessibilityDirect,
                    onOpenAppInfo = onOpenAppInfo,
                    onRequestNotifications = {
                        onNotificationsOnboardingHandled()
                        onRequestNotifications()
                    },
                    onSkipStep = {
                        when (currentStep) {
                            PermissionOnboardingStep.OVERLAY -> skippedOverlayThisSession = true
                            PermissionOnboardingStep.ACCESSIBILITY -> skippedAccessibilityThisSession = true
                            PermissionOnboardingStep.NOTIFICATIONS -> onNotificationsOnboardingHandled()
                        }
                    },
                )
            }
            RootDestination.SETTINGS -> {
                SettingsScreen(
                    state = state,
                    padState = padState,
                    isSharingApp = isSharingApp,
                    snackbarHostState = snackbarHostState,
                    onBack = { showSettings = false },
                    onShareApp = onShareApp,
                    onRequestAccessibility = onRequestAccessibility,
                    onShowTargetDotChanged = onShowTargetDotChanged,
                    onTimerEnabledChanged = onTimerEnabledChanged,
                    onRunDurationChanged = onRunDurationChanged,
                    onRestDurationChanged = onRestDurationChanged,
                    onTestPadTap = onTestPadTap,
                    onResetTestPad = onResetTestPad,
                )
            }
            RootDestination.HOME -> {
                HomeDashboard(
                    state = state,
                    isSharingApp = isSharingApp,
                    snackbarHostState = snackbarHostState,
                    onShowBubble = {
                        if (!state.hasOverlayPermission) {
                            reopenOnboarding()
                        } else {
                            onShowBubble()
                        }
                    },
                    onHideBubble = onHideBubble,
                    onStopTapping = onStopTapping,
                    onShareApp = onShareApp,
                    onOpenSettings = { showSettings = true },
                    onResumeSetup = reopenOnboarding,
                    onOpenTargetAppPicker = onOpenTargetAppPicker,
                    onClearTargetApp = onClearTargetApp,
                    onLaunchTargetApp = onLaunchTargetApp,
                    onDismissStopNotice = onDismissStopNotice,
                    onAddSpot = onAddSpot,
                    onSelectSpot = onSelectSpot,
                    onRemoveSpot = onRemoveSpot,
                    onSpotEnabledChanged = onSpotEnabledChanged,
                    onSpotRangeChanged = onSpotRangeChanged,
                    onSpotMinTpsChanged = onSpotMinTpsChanged,
                    onSpotMaxTpsChanged = onSpotMaxTpsChanged,
                    onSpotPositionChanged = onSpotPositionChanged,
                    onPersistSpots = onPersistSpots,
                    onPickWithCrosshair = {
                        if (!state.hasOverlayPermission) {
                            reopenOnboarding()
                        } else {
                            onPickWithCrosshair()
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun HomeDashboard(
    state: TapRuntimeState,
    isSharingApp: Boolean,
    snackbarHostState: SnackbarHostState,
    onShowBubble: () -> Unit,
    onHideBubble: () -> Unit,
    onStopTapping: () -> Unit,
    onShareApp: () -> Unit,
    onOpenSettings: () -> Unit,
    onResumeSetup: () -> Unit,
    onOpenTargetAppPicker: () -> Unit,
    onClearTargetApp: () -> Unit,
    onLaunchTargetApp: (String) -> Unit,
    onDismissStopNotice: () -> Unit,
    onAddSpot: () -> Unit,
    onSelectSpot: (Int) -> Unit,
    onRemoveSpot: (Int) -> Unit,
    onSpotEnabledChanged: (Int, Boolean) -> Unit,
    onSpotRangeChanged: (spotId: Int, minTps: Int, maxTps: Int) -> Unit,
    onSpotMinTpsChanged: (spotId: Int, minTps: Int) -> Unit,
    onSpotMaxTpsChanged: (spotId: Int, maxTps: Int) -> Unit,
    onSpotPositionChanged: (spotId: Int, x: Int, y: Int, persist: Boolean) -> Unit,
    onPersistSpots: () -> Unit,
    onPickWithCrosshair: () -> Unit,
) {
    val permissionsDoneCount = listOf(
        state.hasOverlayPermission,
        state.hasAccessibilityPermission,
    ).count { it }
    val needsSetup = permissionsDoneCount < 2

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp),
            ) {
                // Branded top bar with Share APK & Settings actions
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 18.dp, end = 8.dp, top = 8.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .background(
                                color = when {
                                    state.isTapping -> MaterialTheme.colorScheme.error
                                    state.isResting -> MaterialTheme.colorScheme.secondary
                                    else -> MaterialTheme.colorScheme.primary
                                },
                                shape = CircleShape,
                            ),
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                    )

                    IconButton(
                        onClick = onShareApp,
                        enabled = !isSharingApp,
                        modifier = Modifier.testTag("share_app_button"),
                    ) {
                        if (isSharingApp) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = stringResource(R.string.cd_share_app),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.testTag("settings_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = stringResource(R.string.cd_open_settings),
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    item(key = "hero") {
                        HeroStatusCard(
                            state = state,
                            onShowBubble = onShowBubble,
                            onHideBubble = onHideBubble,
                            onStopTapping = onStopTapping,
                            onOpenTargetAppPicker = onOpenTargetAppPicker,
                            onOpenSettings = onOpenSettings,
                        )
                    }

                    if (needsSetup) {
                        item(key = "setup_banner") {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(MaterialTheme.shapes.medium)
                                    .clickable(onClick = onResumeSetup),
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.55f)),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 14.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.WarningAmber,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = stringResource(R.string.label_setup_banner, permissionsDoneCount),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    FilledTonalButton(
                                        onClick = onResumeSetup,
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("setup_banner_button"),
                                        shape = MaterialTheme.shapes.small,
                                        colors = ButtonDefaults.filledTonalButtonColors(
                                            containerColor = MaterialTheme.colorScheme.secondary,
                                            contentColor = MaterialTheme.colorScheme.onSecondary,
                                        ),
                                    ) {
                                        Text(
                                            text = stringResource(R.string.action_setup),
                                            style = MaterialTheme.typography.labelLarge,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    item(key = "target_app") {
                        TargetAppSection(
                            state = state,
                            onOpenPicker = onOpenTargetAppPicker,
                            onClearTargetApp = onClearTargetApp,
                            onLaunchTargetApp = onLaunchTargetApp,
                            onDismissStopNotice = onDismissStopNotice,
                        )
                    }

                    item(key = "spots_config") {
                        TapConfigSection(
                            state = state,
                            onAddSpot = onAddSpot,
                            onSelectSpot = onSelectSpot,
                            onRemoveSpot = onRemoveSpot,
                            onSpotEnabledChanged = onSpotEnabledChanged,
                            onSpotRangeChanged = onSpotRangeChanged,
                            onSpotMinTpsChanged = onSpotMinTpsChanged,
                            onSpotMaxTpsChanged = onSpotMaxTpsChanged,
                            onSpotPositionChanged = onSpotPositionChanged,
                            onPersistSpots = onPersistSpots,
                            onPickWithCrosshair = onPickWithCrosshair,
                        )
                    }

                    item(key = "settings_shortcut") {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.large)
                                .clickable(onClick = onOpenSettings)
                                .testTag("open_settings_footer_button"),
                            shape = MaterialTheme.shapes.large,
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .background(
                                            MaterialTheme.colorScheme.tertiaryContainer,
                                            RoundedCornerShape(10.dp),
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Tune,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.tertiary,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.title_settings),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = stringResource(R.string.label_more_in_settings),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    item(key = "footer_space") {
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                }
            }
        }
    }
}
