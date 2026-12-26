package com.example.ui.components

import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.TapRuntimeState

enum class PermissionOnboardingStep {
    OVERLAY,
    ACCESSIBILITY,
    NOTIFICATIONS,
}

fun pendingOnboardingSteps(
    state: TapRuntimeState,
    notificationsHandled: Boolean,
): List<PermissionOnboardingStep> = buildList {
    if (!state.hasOverlayPermission) add(PermissionOnboardingStep.OVERLAY)
    if (!state.hasAccessibilityPermission) add(PermissionOnboardingStep.ACCESSIBILITY)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        !state.hasNotificationPermission &&
        !notificationsHandled
    ) {
        add(PermissionOnboardingStep.NOTIFICATIONS)
    }
}

@Composable
fun PermissionOnboardingScreen(
    step: PermissionOnboardingStep,
    stepNumber: Int,
    totalSteps: Int,
    onRequestOverlay: () -> Unit,
    onAgreeAndEnableAccessibility: () -> Unit,
    onOpenAppInfo: () -> Unit,
    onRequestNotifications: () -> Unit,
    onSkipStep: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val progress by animateFloatAsState(
        targetValue = (stepNumber.toFloat() / totalSteps.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f),
        label = "onboarding_progress",
    )

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 520.dp)
                    .padding(horizontal = 24.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                // Top progress & step badge
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .background(MaterialTheme.colorScheme.primary, CircleShape),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Text(
                                text = stringResource(R.string.onboarding_step_label, stepNumber, totalSteps),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(50)),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    )
                }

                // Centered animated step content
                AnimatedContent(
                    targetState = step,
                    transitionSpec = {
                        (slideInHorizontally { it / 3 } + fadeIn()) togetherWith
                            (slideOutHorizontally { -it / 3 } + fadeOut())
                    },
                    label = "permission_step_transition",
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                ) { currentStep ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(vertical = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        when (currentStep) {
                            PermissionOnboardingStep.OVERLAY -> StepContent(
                                icon = Icons.Outlined.Layers,
                                accentColor = MaterialTheme.colorScheme.primary,
                                title = stringResource(R.string.onboarding_overlay_title),
                                description = stringResource(R.string.onboarding_overlay_desc),
                                howToText = stringResource(R.string.onboarding_overlay_how),
                                extraContent = null,
                            )
                            PermissionOnboardingStep.ACCESSIBILITY -> StepContent(
                                icon = Icons.Outlined.TouchApp,
                                accentColor = MaterialTheme.colorScheme.tertiary,
                                title = stringResource(R.string.onboarding_accessibility_title),
                                description = stringResource(R.string.disclosure_body_purpose),
                                howToText = stringResource(R.string.onboarding_accessibility_how),
                                extraContent = {
                                    Surface(
                                        shape = MaterialTheme.shapes.medium,
                                        color = MaterialTheme.colorScheme.surface,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(14.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            OnboardingBullet(
                                                icon = Icons.Outlined.Shield,
                                                text = stringResource(R.string.disclosure_no_screen_read),
                                            )
                                            OnboardingBullet(
                                                icon = Icons.Outlined.Lock,
                                                text = stringResource(R.string.disclosure_no_data_collection),
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(10.dp))

                                    TextButton(
                                        onClick = onOpenAppInfo,
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("onboarding_app_info_button"),
                                    ) {
                                        Text(
                                            text = stringResource(R.string.onboarding_accessibility_restricted),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.secondary,
                                            textAlign = TextAlign.Center,
                                        )
                                    }
                                },
                            )
                            PermissionOnboardingStep.NOTIFICATIONS -> StepContent(
                                icon = Icons.Outlined.Notifications,
                                accentColor = MaterialTheme.colorScheme.secondary,
                                title = stringResource(R.string.onboarding_notif_title),
                                description = stringResource(R.string.onboarding_notif_desc),
                                howToText = null,
                                extraContent = null,
                            )
                        }
                    }
                }

                // Bottom CTA + Skip
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val primaryLabel = when (step) {
                        PermissionOnboardingStep.OVERLAY -> stringResource(R.string.onboarding_overlay_cta)
                        PermissionOnboardingStep.ACCESSIBILITY -> stringResource(R.string.action_agree_continue)
                        PermissionOnboardingStep.NOTIFICATIONS -> stringResource(R.string.onboarding_notif_cta)
                    }
                    val primaryAction = when (step) {
                        PermissionOnboardingStep.OVERLAY -> onRequestOverlay
                        PermissionOnboardingStep.ACCESSIBILITY -> onAgreeAndEnableAccessibility
                        PermissionOnboardingStep.NOTIFICATIONS -> onRequestNotifications
                    }
                    val primaryColor = when (step) {
                        PermissionOnboardingStep.OVERLAY -> MaterialTheme.colorScheme.primary
                        PermissionOnboardingStep.ACCESSIBILITY -> MaterialTheme.colorScheme.tertiary
                        PermissionOnboardingStep.NOTIFICATIONS -> MaterialTheme.colorScheme.secondary
                    }

                    Button(
                        onClick = primaryAction,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .testTag("onboarding_primary_button"),
                        shape = MaterialTheme.shapes.medium,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = primaryColor,
                            contentColor = MaterialTheme.colorScheme.background,
                        ),
                    ) {
                        Text(
                            text = primaryLabel,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    TextButton(
                        onClick = onSkipStep,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("onboarding_skip_button"),
                    ) {
                        Text(
                            text = stringResource(R.string.action_skip_for_now),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StepContent(
    icon: ImageVector,
    accentColor: Color,
    title: String,
    description: String,
    howToText: String?,
    extraContent: (@Composable () -> Unit)?,
) {
    // Glowing layered icon badge
    Box(
        modifier = Modifier
            .size(112.dp)
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        accentColor.copy(alpha = 0.28f),
                        Color.Transparent,
                    ),
                ),
                CircleShape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier.size(74.dp),
            shape = RoundedCornerShape(24.dp),
            color = accentColor.copy(alpha = 0.14f),
            border = BorderStroke(1.5.dp, accentColor.copy(alpha = 0.55f)),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(34.dp),
                )
            }
        }
    }

    Spacer(modifier = Modifier.height(22.dp))

    Text(
        text = title,
        style = MaterialTheme.typography.headlineMedium,
        color = MaterialTheme.colorScheme.onSurface,
        textAlign = TextAlign.Center,
    )

    Spacer(modifier = Modifier.height(10.dp))

    Text(
        text = description,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )

    if (howToText != null) {
        Spacer(modifier = Modifier.height(16.dp))
        Surface(
            shape = MaterialTheme.shapes.small,
            color = accentColor.copy(alpha = 0.10f),
            border = BorderStroke(1.dp, accentColor.copy(alpha = 0.30f)),
        ) {
            Text(
                text = howToText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            )
        }
    }

    if (extraContent != null) {
        Spacer(modifier = Modifier.height(14.dp))
        extraContent()
    }
}

@Composable
private fun OnboardingBullet(
    icon: ImageVector,
    text: String,
) {
    Row(verticalAlignment = Alignment.Top) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(16.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}
