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

/** A floating glass look: see-through body, bright top edge and a soft shadow. No live blur or refraction. */
@Composable
internal fun Modifier.glass(shape: Shape): Modifier {
    val cs = MaterialTheme.colorScheme
    return this
        .shadow(8.dp, shape, clip = false)
        .clip(shape)
        // Solid base first, so the shadow does not show through the see-through layer.
        .background(cs.background)
        .background(Brush.verticalGradient(listOf(cs.surface.copy(alpha = 0.95f), cs.surfaceVariant.copy(alpha = 0.55f))))
        .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.8f), cs.outlineVariant)), shape)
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
