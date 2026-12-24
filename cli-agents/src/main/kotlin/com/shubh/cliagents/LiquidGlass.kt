package com.shubh.cliagents

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy

/** Liquid glass with Kyant's Backdrop library (Apache-2.0): it bends and blurs what [backdrop] recorded. */
@Composable
internal fun Modifier.liquidGlass(backdrop: Backdrop, shape: androidx.compose.foundation.shape.CornerBasedShape): Modifier {
    val tint = MaterialTheme.colorScheme.surface.copy(alpha = 0.55f)
    return this.drawBackdrop(
        backdrop = backdrop,
        shape = { shape },
        effects = {
            vibrancy()
            blur(4.dp.toPx())
            lens(16.dp.toPx(), 32.dp.toPx())
        },
        onDrawSurface = { drawRect(tint) },
    )
}

/** Soft patches of colour behind the panel, so the glass has something to bend. */
@Composable
internal fun GlassWallpaper(modifier: Modifier) {
    val cs = MaterialTheme.colorScheme
    Canvas(modifier) {
        drawRect(cs.background)
        fun blob(color: Color, x: Float, y: Float) {
            val center = Offset(size.width * x, size.height * y)
            val radius = size.width * 0.45f
            drawCircle(Brush.radialGradient(listOf(color.copy(alpha = 0.45f), Color.Transparent), center, radius), radius, center)
        }
        blob(cs.primary, 0.12f, 0.96f)
        blob(Color(0xFF3F9CE0), 0.62f, 1.0f)
        blob(Color(0xFFB36AD6), 0.95f, 0.9f)
        // Higher up too, so cards on the Agents and Settings pages have colour behind them.
        blob(cs.primary, 0.95f, 0.2f)
        blob(Color(0xFF3F9CE0), 0.05f, 0.5f)
    }
}
