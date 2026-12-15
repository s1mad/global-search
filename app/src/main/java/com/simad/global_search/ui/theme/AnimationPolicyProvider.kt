package com.simad.global_search.ui.theme

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.PowerManager
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleStartEffect
import com.simad.global_search.core.settings.AnimationPreferences
import com.simad.global_search.core.settings.AnimationType
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext

internal val LocalAnimationPolicy = compositionLocalOf { AnimationPreferences().resolve(null, false, false) }

@Composable
internal fun AnimationPolicyProvider(
    preferences: AnimationPreferences,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current.applicationContext
    val battery = if (preferences.requiresBattery) rememberDeviceBattery(context) else null
    val powerSaver = preferences.requiresPowerSaver && rememberPowerSaver(context)
    val policy = remember(preferences, battery, powerSaver) {
        preferences.resolve(battery?.percent, battery?.pluggedIn ?: false, powerSaver)
    }
    CompositionLocalProvider(LocalAnimationPolicy provides policy, content = content)
}

@Composable
internal fun animationsEnabled(type: AnimationType): Boolean = LocalAnimationPolicy.current.isEnabled(type)

@Composable
internal fun motionColorAsState(
    type: AnimationType,
    targetValue: Color,
    animationSpec: FiniteAnimationSpec<Color>,
    label: String,
): State<Color> = if (animationsEnabled(type)) {
    animateColorAsState(targetValue = targetValue, animationSpec = animationSpec, label = label)
} else {
    rememberUpdatedState(targetValue)
}

@Composable
internal fun <T> MotionCrossfade(
    type: AnimationType,
    targetState: T,
    modifier: Modifier = Modifier,
    animationSpec: FiniteAnimationSpec<Float>,
    label: String,
    content: @Composable (T) -> Unit,
) {
    if (animationsEnabled(type)) {
        Crossfade(targetState = targetState, modifier = modifier, animationSpec = animationSpec, label = label, content = content)
    } else {
        Box(modifier = modifier) { content(targetState) }
    }
}

private data class DeviceBattery(
    val percent: Int?,
    val pluggedIn: Boolean,
)

private fun Intent?.deviceBattery(): DeviceBattery? {
    if (this == null) return null
    val level = getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
    val scale = getIntExtra(BatteryManager.EXTRA_SCALE, -1)
    val percent = if (level in 0..scale && scale > 0) level * 100 / scale else null
    return DeviceBattery(percent, getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0)
}

@Composable
private fun rememberDeviceBattery(context: Context): DeviceBattery? {
    val filter = remember { IntentFilter(Intent.ACTION_BATTERY_CHANGED) }
    var battery by remember(context) { mutableStateOf(context.registerReceiver(null, filter).deviceBattery()) }
    LifecycleStartEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(
                context: Context,
                intent: Intent,
            ) {
                battery = intent.deviceBattery()
            }
        }
        battery = ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_EXPORTED).deviceBattery()
        onStopOrDispose { context.unregisterReceiver(receiver) }
    }
    return battery
}

@Composable
private fun rememberPowerSaver(context: Context): Boolean {
    val manager = remember(context) { context.getSystemService(PowerManager::class.java) }
    var enabled by remember(manager) { mutableStateOf(manager.isPowerSaveMode) }
    LifecycleStartEffect(manager) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(
                context: Context,
                intent: Intent,
            ) {
                enabled = manager.isPowerSaveMode
            }
        }
        val filter = IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
        enabled = manager.isPowerSaveMode
        onStopOrDispose { context.unregisterReceiver(receiver) }
    }
    return enabled
}

internal suspend fun <T> withAnimationEnabled(
    enabled: () -> Boolean,
    block: suspend () -> T,
): T {
    val inherited = coroutineContext[MotionDurationScale]
    val scale = object : MotionDurationScale {
        override val scaleFactor: Float get() = if (enabled()) inherited?.scaleFactor ?: 1f else 0f
    }
    return withContext(scale) { block() }
}
