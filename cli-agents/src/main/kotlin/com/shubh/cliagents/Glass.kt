package com.shubh.cliagents

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** The recorded wallpaper the glass bends; null where there is none (dialogs, other screens). */
internal val LocalGlass = androidx.compose.runtime.staticCompositionLocalOf<com.kyant.backdrop.Backdrop?> { null }

/** Liquid glass when there is a wallpaper behind, else a plain see-through card. */
@Composable
internal fun Modifier.glass(shape: Shape): Modifier {
    val cs = MaterialTheme.colorScheme
    val backdrop = LocalGlass.current
    if (backdrop != null && shape is androidx.compose.foundation.shape.CornerBasedShape) {
        return liquidGlass(backdrop, shape)
    }
    return this
        .clip(shape)
        .background(cs.surface)
        .border(1.dp, cs.outlineVariant, shape)
}

/** Outline icons from Lucide (https://lucide.dev, ISC license). Tinted by the caller. */
internal fun lucide(name: String, path: String): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
        .addPath(
            addPathNodes(path),
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        )
        .build()
