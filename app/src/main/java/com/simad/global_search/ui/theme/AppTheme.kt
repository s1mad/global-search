package com.simad.global_search.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.simad.global_search.core.settings.AnimationPreferences
import com.simad.global_search.core.settings.Appearance
import com.simad.global_search.core.settings.IconCorners
import com.simad.global_search.core.settings.SearchPreferences
import com.simad.global_search.core.settings.ThemePalette
import com.simad.global_search.platform.AppIcons
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

internal fun StateFlow<SearchPreferences>.appearanceState(
    scope: CoroutineScope,
): StateFlow<AppAppearance> = map { it.toAppAppearance() }
    .distinctUntilChanged()
    .stateIn(
        scope = scope,
        started = SharingStarted.WhileSubscribed(),
        initialValue = value.toAppAppearance(),
    )

@Composable
internal fun AppTheme(
    appearanceState: StateFlow<AppAppearance>,
    content: @Composable () -> Unit,
) {
    val appearance by appearanceState.collectAsStateWithLifecycle()
    val iconGeneration by AppIcons.generation.collectAsStateWithLifecycle()
    CompositionLocalProvider(
        LocalIconGeneration provides iconGeneration,
        LocalLeftHanded provides appearance.leftHanded,
    ) {
        AnimationPolicyProvider(appearance.animation) {
            SearchTheme(
                appearance = appearance.mode,
                palette = appearance.palette,
                iconCornerRadius = appearance.iconCornerRadius,
                iconSize = appearance.iconSize,
                content = content,
            )
        }
    }
}

internal data class AppAppearance(
    val animation: AnimationPreferences,
    val mode: Appearance,
    val palette: ThemePalette,
    val iconCornerRadius: Float,
    val iconSize: Int,
    val leftHanded: Boolean,
)

private fun SearchPreferences.toAppAppearance() = AppAppearance(
    animation = animation,
    mode = appearance,
    palette = palette,
    iconCornerRadius = iconCornerRadius,
    iconSize = iconSize,
    leftHanded = leftHanded,
)

@Composable
fun SearchTheme(
    appearance: Appearance = Appearance.SYSTEM,
    palette: ThemePalette,
    iconCornerRadius: Float = IconCorners.DEFAULT_RADIUS,
    iconSize: Int = IconCorners.DEFAULT_SIZE,
    content: @Composable () -> Unit,
) {
    val dark = when (appearance) {
        Appearance.SYSTEM -> isSystemInDarkTheme()
        Appearance.DARK -> true
        Appearance.LIGHT -> false
    }
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val target = remember(palette, dark, context, configuration) {
        searchPalette(
            context = context,
            palette = palette,
            dark = dark,
        )
    }
    val displayed = animateColorScheme(target)
    SideEffect {
        (context as? Activity)?.let { activity ->
            val controller = WindowCompat.getInsetsController(
                activity.window,
                activity.window.decorView,
            )
            controller.isAppearanceLightStatusBars = !dark
            controller.isAppearanceLightNavigationBars = !dark
            if (Build.VERSION.SDK_INT >= 29) {
                activity.window.isNavigationBarContrastEnforced = false
                activity.window.isStatusBarContrastEnforced = false
            }
        }
    }
    CompositionLocalProvider(
        LocalIconCornerRadius provides iconCornerRadius,
        LocalIconSize provides iconSize,
    ) {
        MaterialTheme(
            colorScheme = displayed,
            shapes = Shapes(extraLarge = RoundedCornerShape(AppDimensions.GroupOuterCorner)),
            content = content,
        )
    }
}

internal val LocalIconCornerRadius = staticCompositionLocalOf { IconCorners.DEFAULT_RADIUS }
internal val LocalIconSize = staticCompositionLocalOf { IconCorners.DEFAULT_SIZE }
internal val LocalIconGeneration = staticCompositionLocalOf { 0 }
internal val LocalLeftHanded = compositionLocalOf { false }
