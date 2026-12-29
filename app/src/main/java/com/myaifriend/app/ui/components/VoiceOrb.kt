package com.myaifriend.app.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.myaifriend.app.ui.VoiceState
import kotlin.math.sin

@Composable
fun VoiceOrb(
    state: VoiceState,
    isMuted: Boolean,
    inputLevel: Float,
    outputLevel: Float,
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val transition = rememberInfiniteTransition(label = "orb")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (Math.PI * 2).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "orbPhase",
    )

    val (coreColor, rimColor, glowColor) = when {
        state == VoiceState.LISTENING && isMuted -> Triple(
            Color(0xFF475569),
            Color(0xFFCBD5E1),
            Color(0x3364748B),
        )
        state == VoiceState.LISTENING -> Triple(
            Color(0xFF0E9F87),
            Color(0xFFA7F3D0),
            Color(0x5510B981),
        )
        state == VoiceState.SPEAKING -> Triple(
            Color(0xFF2563EB),
            Color(0xFFBAE6FD),
            Color(0x6638BDF8),
        )
        state == VoiceState.CONNECTING || state == VoiceState.RECONNECTING -> Triple(
            Color(0xFFD97706),
            Color(0xFFFDE68A),
            Color(0x4DF59E0B),
        )
        state == VoiceState.ERROR -> Triple(
            Color(0xFFBE123C),
            Color(0xFFFECDD3),
            Color(0x4DF43F5E),
        )
        else -> Triple(
            Color(0xFF1E3A5F),
            Color(0xFF93C5FD),
            Color(0x3838BDF8),
        )
    }

    val audioEnergy = when {
        state == VoiceState.SPEAKING -> outputLevel
        state == VoiceState.LISTENING && !isMuted -> inputLevel
        else -> 0f
    }.coerceIn(0f, 1f)

    Canvas(
        modifier = modifier
            .size(280.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onTap,
            )
    ) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val baseRadius = size.minDimension * 0.29f
        val breathe = sin(phase) * 4f
        val radius = baseRadius + audioEnergy * 24f + breathe

        // Outer ambient bloom
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(glowColor, Color.Transparent),
                center = center,
                radius = size.minDimension * 0.5f,
            ),
            radius = size.minDimension * 0.5f,
            center = center,
        )

        // Acoustic wave rings
        val ringCount = if (state == VoiceState.SPEAKING) 3 else 2
        for (i in 0 until ringCount) {
            val progress = ((phase / (Math.PI * 2f).toFloat()) + i.toFloat() / ringCount) % 1f
            val r = radius + 12f + progress * (size.minDimension * 0.16f)
            val alpha = (1f - progress) * (0.18f + audioEnergy * 0.32f)
            drawCircle(
                color = rimColor.copy(alpha = alpha),
                radius = r,
                center = center,
                style = Stroke(width = 1.6f),
            )
        }

        // Core luminous sphere
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    rimColor.copy(alpha = 0.85f),
                    coreColor,
                    Color(0xFF0A1426),
                ),
                center = Offset(center.x - radius * 0.28f, center.y - radius * 0.32f),
                radius = radius * 1.45f,
            ),
            radius = radius,
            center = center,
        )

        // Soft rim stroke
        drawCircle(
            color = rimColor.copy(alpha = 0.65f + audioEnergy * 0.25f),
            radius = radius,
            center = center,
            style = Stroke(width = 2.2f),
        )
    }
}
