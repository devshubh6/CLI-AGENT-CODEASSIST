package com.shubh.cliagents

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontFamily

/** The serif face the Claude app uses for answers and big titles. */
internal val ClaudeSerif: FontFamily = FontFamily.Serif

/** The terracotta accent of the Claude app. */
internal val ClaudeOrange = Color(0xFFC96442)

/**
 * Makes the whole panel look like the Claude phone app: warm paper background, white cards with hairline borders,
 * a terracotta accent. It follows the IDE: dark when the IDE is dark, light when the IDE is light.
 * Every screen of the plugin reads its colours from [MaterialTheme.colorScheme], so this one place restyles them all.
 */
@Composable
internal fun ClaudeTheme(content: @Composable () -> Unit) {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val scheme = if (dark) {
        darkColorScheme(
            primary = Color(0xFFD97757),
            onPrimary = Color(0xFFFFFFFF),
            primaryContainer = Color(0xFF4A2E22),
            onPrimaryContainer = Color(0xFFF2C9B8),
            secondary = Color(0xFFA8A69E),
            onSecondary = Color(0xFF1F1E1D),
            background = Color(0xFF262624),
            onBackground = Color(0xFFFAF9F5),
            surface = Color(0xFF30302E),
            surfaceContainerLowest = Color(0xFF1F1E1D),
            surfaceContainerLow = Color(0xFF2B2B29),
            surfaceContainer = Color(0xFF30302E),
            surfaceContainerHigh = Color(0xFF353533),
            surfaceContainerHighest = Color(0xFF3A3937),
            onSurface = Color(0xFFFAF9F5),
            surfaceVariant = Color(0xFF3A3937),
            onSurfaceVariant = Color(0xFFA8A69E),
            outline = Color(0xFF55544F),
            outlineVariant = Color(0xFF42413D),
            error = Color(0xFFE57373),
        )
    } else {
        lightColorScheme(
            primary = ClaudeOrange,
            onPrimary = Color(0xFFFFFFFF),
            primaryContainer = Color(0xFFF6E4DB),
            onPrimaryContainer = Color(0xFF7F3A20),
            secondary = Color(0xFF6B6A65),
            onSecondary = Color(0xFFFFFFFF),
            background = Color(0xFFFAF9F5),
            onBackground = Color(0xFF1F1E1D),
            surface = Color(0xFFFFFFFF),
            surfaceContainerLowest = Color(0xFFFFFFFF),
            surfaceContainerLow = Color(0xFFFBFAF7),
            surfaceContainer = Color(0xFFFFFFFF),
            surfaceContainerHigh = Color(0xFFFFFFFF),
            surfaceContainerHighest = Color(0xFFF0EEE6),
            onSurface = Color(0xFF1F1E1D),
            surfaceVariant = Color(0xFFF0EEE6),
            onSurfaceVariant = Color(0xFF6B6A65),
            outline = Color(0xFFC9C7BD),
            outlineVariant = Color(0xFFE8E6DC),
            error = Color(0xFFB53333),
        )
    }
    MaterialTheme(colorScheme = scheme) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = scheme.background,
            contentColor = scheme.onBackground,
            content = content,
        )
    }
}
