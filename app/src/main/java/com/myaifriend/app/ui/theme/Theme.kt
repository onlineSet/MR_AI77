package com.myaifriend.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val ObsidianBg = Color(0xFF06090F)
val SurfaceDark = Color(0xFF0D1320)
val SkyAccent = Color(0xFF38BDF8)
val EmeraldListen = Color(0xFF10B981)
val AmberConnect = Color(0xFFF59E0B)
val RoseEnd = Color(0xFFF43F5E)
val TextPrimary = Color(0xFFF2F5F9)
val TextSecondary = Color(0xFF94A1B5)

private val DarkPalette = darkColorScheme(
    primary = SkyAccent,
    secondary = EmeraldListen,
    background = ObsidianBg,
    surface = SurfaceDark,
    onPrimary = Color(0xFF04111D),
    onBackground = TextPrimary,
    onSurface = TextPrimary,
)

@Composable
fun MyAIFriendTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkPalette,
        content = content,
    )
}
