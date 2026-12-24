package com.shubh.cliagents

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * Icons used in the panel, in the Lucide outline style (see [lucide], 24 x 24 viewport). A plugin has no `R`
 * resources, so every icon is a vector drawn from path data. The single colour ones are tinted by the caller.
 */
internal object Ic {
    private const val RING = "M2 12a10 10 0 1 0 20 0a10 10 0 1 0-20 0"

    val Send = lucide("send", "M22 2L11 13M22 2l-7 20-4-9-9-4z")
    val Copy = lucide("copy", "M10 8h10a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2H10a2 2 0 0 1-2-2V10a2 2 0 0 1 2-2zM4 16a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2h10a2 2 0 0 1 2 2")
    val Stop = lucide("square", "M5 3h14a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2z")
    val Agents = lucide("users", "M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2M5 7a4 4 0 1 0 8 0a4 4 0 1 0-8 0M22 21v-2a4 4 0 0 0-3-3.87M16 3.13a4 4 0 0 1 0 7.75")
    val Play = lucide("play", "M6 3l14 9-14 9z")
    val Add = lucide("plus", "M5 12h14M12 5v14")
    val Close = lucide("x", "M18 6L6 18M6 6l12 12")
    val Refresh = lucide("refresh", "M3 12a9 9 0 0 1 15-6.7L21 8M21 3v5h-5M21 12a9 9 0 0 1-15 6.7L3 16M8 16H3v5")
    val Delete = lucide("trash", "M3 6h18M19 6v14a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V6M8 6V4a2 2 0 0 1 2-2h4a2 2 0 0 1 2 2v2M10 11v6M14 11v6")
    val Download = lucide("download", "M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4M7 10l5 5 5-5M12 15V3")
    val Build = lucide("wrench", "M14.7 6.3a1 1 0 0 0 0 1.4l1.6 1.6a1 1 0 0 0 1.4 0l3.77-3.77a6 6 0 0 1-7.94 7.94l-6.91 6.91a2.12 2.12 0 0 1-3-3l6.91-6.91a6 6 0 0 1 7.94-7.94z")
    val Folder = lucide("folder", "M20 20a2 2 0 0 0 2-2V8a2 2 0 0 0-2-2h-8l-2-3H4a2 2 0 0 0-2 2v13a2 2 0 0 0 2 2z")
    val Lock = lucide("lock", "M5 11h14a2 2 0 0 1 2 2v7a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-7a2 2 0 0 1 2-2zM7 11V7a5 5 0 0 1 10 0v4")
    val Bulb = lucide("lightbulb", "M15 14c.2-1 .7-1.7 1.5-2.5A5.5 5.5 0 0 0 18 8a6 6 0 0 0-12 0c0 1 .2 2.2 1.5 3.5.7.7 1.3 1.5 1.5 2.5M9 18h6M10 22h4")
    val ArrowDown = lucide("chevron_down", "M6 9l6 6 6-6")
    val ArrowUp = lucide("chevron_up", "M18 15l-6-6-6 6")
    val Chat = lucide("message", "M21 15a2 2 0 0 1-2 2H7l-4 4V5a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2z")
    val Terminal = lucide("terminal", "M4 17l6-6-6-6M12 19h8")
    val Code = lucide("code", "M16 18l6-6-6-6M8 6l-6 6 6 6")
    val Sparkle = lucide("sparkles", "M12 3l1.9 5.8a2 2 0 0 0 1.3 1.3L21 12l-5.8 1.9a2 2 0 0 0-1.3 1.3L12 21l-1.9-5.8a2 2 0 0 0-1.3-1.3L3 12l5.8-1.9a2 2 0 0 0 1.3-1.3zM19 3v4M21 5h-4")
    val Warning = lucide("triangle_alert", "M10.3 3.9L1.8 18a2 2 0 0 0 1.7 3h17a2 2 0 0 0 1.7-3L13.7 3.9a2 2 0 0 0-3.4 0zM12 9v4M12 17h.01")
    val Error = lucide("circle_alert", RING + "M12 8v4M12 16h.01")
    val Info = lucide("info", RING + "M12 16v-4M12 8h.01")
    val Check = lucide("circle_check", RING + "M9 12l2 2 4-4")
    val Circle = lucide("circle", RING)
    val Hourglass = lucide("hourglass", "M5 22h14M5 2h14M17 22v-4.2a2 2 0 0 0-.6-1.4L12 12l-4.4 4.4a2 2 0 0 0-.6 1.4V22M7 2v4.2a2 2 0 0 0 .6 1.4L12 12l4.4-4.4a2 2 0 0 0 .6-1.4V2")
    val Eye = lucide("eye", "M2 12s3-7 10-7 10 7 10 7-3 7-10 7-10-7-10-7zM9 12a3 3 0 1 0 6 0a3 3 0 1 0-6 0")
    val Image = lucide("image", "M5 3h14a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2zM7 9a2 2 0 1 0 4 0a2 2 0 1 0-4 0M21 15l-3.1-3.1a2 2 0 0 0-2.8 0L6 21")
    val File = lucide("file", "M15 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V7zM14 2v4a2 2 0 0 0 2 2h4")
    val Chart = lucide("chart", "M3 3v16a2 2 0 0 0 2 2h16M18 17V9M13 17V5M8 17v-3")
    val History = lucide("history", "M3 12a9 9 0 1 0 9-9 9.75 9.75 0 0 0-6.74 2.74L3 8M3 3v5h5M12 7v5l4 2")
    val Settings = lucide("sliders", "M21 4h-7M10 4H3M21 12h-9M8 12H3M21 20h-5M12 20H3M14 2v4M8 10v4M16 18v4")
    val Back = lucide("arrow_left", "M12 19l-7-7 7-7M19 12H5")
    val Menu = lucide("menu", "M4 6h16M4 12h16M4 18h16")
    val ArrowUpward = lucide("arrow_up", "M5 12l7-7 7 7M12 19V5")
    val Compose = lucide("square_pen", "M12 3H5a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2v-7M18.4 2.6a2.1 2.1 0 0 1 3 3L12 15l-4 1 1-4z")
    val Plan = lucide("clipboard_list", "M9 2h6v4H9zM16 4h2a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2h2M12 11h4M12 16h4M8 11h.01M8 16h.01")
    val Tick = lucide("check", "M20 6L9 17l-5-5")
    val Camera = lucide("camera", "M14.5 4h-5L7 7H4a2 2 0 0 0-2 2v9a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2V9a2 2 0 0 0-2-2h-3zM9 13a3 3 0 1 0 6 0a3 3 0 1 0-6 0")

    /** An eight-ray starburst, like the Claude mark. Drawn with strokes; the caller tints it. */
    val Starburst: ImageVector = ImageVector.Builder("starburst", 24.dp, 24.dp, 24f, 24f)
        .addPath(
            addPathNodes("M12,2.5L12,21.5M2.5,12L21.5,12M5.3,5.3L18.7,18.7M18.7,5.3L5.3,18.7"),
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2.4f,
            strokeLineCap = StrokeCap.Round,
        )
        .build()

    /** The plugin logo: dark teal tile, a terminal prompt and a small AI sparkle. Not tinted. */
    val Logo: ImageVector = ImageVector.Builder("logo", 24.dp, 24.dp, 24f, 24f)
        .addPath(
            addPathNodes("M6,2H18A4,4 0 0 1 22,6V18A4,4 0 0 1 18,22H6A4,4 0 0 1 2,18V6A4,4 0 0 1 6,2Z"),
            fill = SolidColor(Color(0xFF0F766E)),
        )
        .addPath(
            addPathNodes("M6.5,8.5L11,12L6.5,15.5"),
            stroke = SolidColor(Color.White),
            strokeLineWidth = 1.9f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        )
        .addPath(
            addPathNodes("M12.5,16H17"),
            stroke = SolidColor(Color.White),
            strokeLineWidth = 1.9f,
            strokeLineCap = StrokeCap.Round,
        )
        .addPath(
            addPathNodes("M17,5.2L17.8,7.2L19.8,8L17.8,8.8L17,10.8L16.2,8.8L14.2,8L16.2,7.2Z"),
            fill = SolidColor(Color(0xFFFFD54F)),
        )
        .build()
}
