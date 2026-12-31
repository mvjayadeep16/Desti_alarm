package com.destinationalarm.app.ui.alarm

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.destinationalarm.app.data.model.AlarmTriggerReason
import com.destinationalarm.app.service.TrackingService
import com.destinationalarm.app.service.TrackingStateHolder
import com.destinationalarm.app.ui.theme.AlertRed
import com.destinationalarm.app.ui.theme.AmberAccent
import com.destinationalarm.app.ui.theme.DestinationAlarmTheme
import com.destinationalarm.app.ui.theme.ElectricCyan
import com.destinationalarm.app.ui.theme.OledBlack
import com.destinationalarm.app.ui.theme.OledBorder
import com.destinationalarm.app.ui.theme.OledSurfaceElevated
import com.destinationalarm.app.ui.theme.TextPrimary
import com.destinationalarm.app.ui.theme.TextSecondary
import java.util.Locale
import kotlin.math.roundToInt

class AlarmActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureLockScreenWake()
        enableEdgeToEdge()

        // Require slide-to-dismiss instead of accidental back-button cancel
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                // Intentionally blocked for half-asleep safety
            }
        })

        val initialName = intent.getStringExtra(EXTRA_DESTINATION_NAME) ?: "Destination"
        val initialMessage = intent.getStringExtra(EXTRA_ALARM_MESSAGE) ?: "Approaching your stop!"
        val initialReason = intent.getStringExtra(EXTRA_ALARM_REASON)
            ?.let { runCatching { AlarmTriggerReason.valueOf(it) }.getOrNull() }

        setContent {
            DestinationAlarmTheme {
                val status by TrackingStateHolder.status.collectAsStateWithLifecycle()
                val destinationName = status.target?.name ?: initialName
                val message = status.alarmMessage ?: initialMessage
                val reason = status.alarmReason ?: initialReason ?: AlarmTriggerReason.RADIUS_REACHED
                val distanceKm = status.distanceMeters?.let { it / 1000f }

                AlarmWakeScreen(
                    destinationName = destinationName,
                    message = message,
                    reason = reason,
                    distanceKm = distanceKm,
                    onSlideDismissed = {
                        val dismissIntent = Intent(this, TrackingService::class.java).apply {
                            action = TrackingService.ACTION_DISMISS_ALARM
                        }
                        startService(dismissIntent)
                        finish()
                    }
                )
            }
        }
    }

    private fun configureLockScreenWake() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
            val keyguardManager = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
            keyguardManager.requestDismissKeyguard(this, null)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    companion object {
        const val EXTRA_DESTINATION_NAME = "extra_dest_name"
        const val EXTRA_ALARM_MESSAGE = "extra_alarm_message"
        const val EXTRA_ALARM_REASON = "extra_alarm_reason"
    }
}

@Composable
private fun AlarmWakeScreen(
    destinationName: String,
    message: String,
    reason: AlarmTriggerReason,
    distanceKm: Float?,
    onSlideDismissed: () -> Unit
) {
    val isOvershoot = reason == AlarmTriggerReason.OVERSHOOT_DETECTED
    val accentColor = if (isOvershoot) AlertRed else ElectricCyan

    val infiniteTransition = rememberInfiniteTransition(label = "alarm_pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = 1.35f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_scale"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(OledBlack)
            .safeDrawingPadding()
            .padding(horizontal = 24.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Top Status Pill
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = accentColor.copy(alpha = 0.16f),
            border = BorderStroke(1.dp, accentColor)
        ) {
            Text(
                text = when (reason) {
                    AlarmTriggerReason.OVERSHOOT_DETECTED -> "OVERSHOOT DETECTED • MAX VOLUME"
                    AlarmTriggerReason.ETA_REACHED -> "ETA ARRIVAL ALERT"
                    AlarmTriggerReason.RADIUS_REACHED -> "DESTINATION RADIUS REACHED"
                },
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = accentColor,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }

        // Center Pulsing Icon + Destination Details
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Box(
                    modifier = Modifier
                        .size(136.dp)
                        .scale(pulseScale)
                        .clip(CircleShape)
                        .background(accentColor.copy(alpha = 0.14f))
                )
                Box(
                    modifier = Modifier
                        .size(96.dp)
                        .clip(CircleShape)
                        .background(accentColor.copy(alpha = 0.28f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isOvershoot) Icons.Default.Warning else Icons.Default.Alarm,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(50.dp)
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            Text(
                text = "WAKE UP",
                style = MaterialTheme.typography.labelMedium,
                color = AmberAccent,
                fontWeight = FontWeight.Bold
            )

            Text(
                text = destinationName,
                style = MaterialTheme.typography.headlineMedium,
                color = TextPrimary,
                textAlign = TextAlign.Center
            )

            if (distanceKm != null) {
                Text(
                    text = String.format(Locale.US, "%.2f km remaining", distanceKm),
                    style = MaterialTheme.typography.titleLarge,
                    color = accentColor
                )
            }

            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 8.dp)
            )
        }

        // Slide-to-Dismiss Gesture Track
        SlideToDismissTrack(
            accentColor = accentColor,
            onDismissed = onSlideDismissed
        )
    }
}

@Composable
private fun SlideToDismissTrack(
    accentColor: Color,
    onDismissed: () -> Unit
) {
    val thumbSizeDp = 64.dp
    val trackPaddingDp = 4.dp
    var dragOffsetPx by remember { mutableFloatStateOf(0f) }
    var dismissed by remember { mutableStateOf(false) }

    val animatedOffsetPx by animateFloatAsState(
        targetValue = dragOffsetPx,
        animationSpec = spring(),
        label = "slide_thumb_offset"
    )

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(72.dp)
            .clip(RoundedCornerShape(36.dp))
            .background(OledSurfaceElevated)
    ) {
        val density = LocalDensity.current
        val maxTrackPx = with(density) {
            (maxWidth - thumbSizeDp - trackPaddingDp * 2).toPx().coerceAtLeast(1f)
        }
        val progress = (animatedOffsetPx / maxTrackPx).coerceIn(0f, 1f)

        Surface(
            modifier = Modifier.fillMaxSize(),
            shape = RoundedCornerShape(36.dp),
            color = Color.Transparent,
            border = BorderStroke(1.dp, OledBorder)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = "SLIDE TO DISMISS ALARM",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary.copy(alpha = (1f - progress * 1.2f).coerceIn(0.15f, 1f)),
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Box(
            modifier = Modifier
                .padding(trackPaddingDp)
                .offset { IntOffset(animatedOffsetPx.roundToInt(), 0) }
                .size(thumbSizeDp)
                .clip(CircleShape)
                .background(accentColor)
                .alpha(if (dismissed) 0.5f else 1f)
                .pointerInput(maxTrackPx) {
                    detectHorizontalDragGestures(
                        onHorizontalDrag = { change, dragAmount ->
                            if (dismissed) return@detectHorizontalDragGestures
                            change.consume()
                            dragOffsetPx = (dragOffsetPx + dragAmount).coerceIn(0f, maxTrackPx)
                        },
                        onDragEnd = {
                            if (dismissed) return@detectHorizontalDragGestures
                            if (dragOffsetPx >= maxTrackPx * 0.85f) {
                                dragOffsetPx = maxTrackPx
                                dismissed = true
                                onDismissed()
                            } else {
                                dragOffsetPx = 0f
                            }
                        },
                        onDragCancel = {
                            if (!dismissed) dragOffsetPx = 0f
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = "Slide to dismiss",
                tint = Color.Black,
                modifier = Modifier.size(34.dp)
            )
        }
    }
}
