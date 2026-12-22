package com.simad.global_search.feature.search.ui.icons

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.simad.global_search.R
import com.simad.global_search.core.search.FileCategory
import com.simad.global_search.ui.AnimatedText
import com.simad.global_search.ui.components.AppSymbol
import com.simad.global_search.ui.components.scaledIconSize
import com.simad.global_search.ui.theme.AppDimensions

@Composable
internal fun FileSearchBadge(
    @DrawableRes icon: Int,
    extension: String?,
) {
    if (extension == null) {
        AppSymbol(
            painter = painterResource(icon),
            contentDescription = null,
        )
        return
    }
    val height = scaledIconSize(AppDimensions.FileFormatHeight, AppDimensions.FileFormatHeightLimit)
    val density = LocalDensity.current
    Column(
        modifier = Modifier.padding(vertical = AppDimensions.FileBadgeInset),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(AppDimensions.ItemGap, Alignment.CenterVertically),
    ) {
        AppSymbol(
            painter = painterResource(icon),
            contentDescription = null,
            modifier = Modifier.weight(AppDimensions.FileTypeIconSize.value, fill = false),
            size = AppDimensions.FileTypeIconSize,
            maximum = AppDimensions.FileTypeIconLimit,
        )
        val colors = MaterialTheme.colorScheme
        Surface(
            modifier = Modifier
                .weight(AppDimensions.FileFormatHeight.value, fill = false)
                .width(AppDimensions.FileFormatWidth)
                .height(height)
                .clearAndSetSemantics {},
            shape = CircleShape,
            color = colors.primary,
            contentColor = colors.onPrimary,
        ) {
            Box(contentAlignment = Alignment.Center) {
                AnimatedText(
                    text = extension,
                    modifier = Modifier.width(AppDimensions.FileFormatLabelWidth),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, lineHeight = 1.2.em, letterSpacing = 0.sp),
                    autoSize = with(density) {
                        TextAutoSize.StepBased(
                            minFontSize = 7.dp.toSp(),
                            maxFontSize = 10
                                .sp
                                .toDp()
                                .coerceIn(7.dp, height * 0.7f)
                                .toSp(),
                            stepSize = 0.25.sp,
                        )
                    },
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

internal val FileCategory.fileSearchIconResource: Int
    get() = when (this) {
        FileCategory.Pdf -> R.drawable.symbol_picture_as_pdf
        FileCategory.Image -> R.drawable.symbol_image
        FileCategory.Video -> R.drawable.symbol_video_file
        FileCategory.Audio -> R.drawable.symbol_audio_file
        FileCategory.Archive -> R.drawable.symbol_archive
        FileCategory.Document -> R.drawable.symbol_description
        FileCategory.Other -> R.drawable.symbol_draft
    }
