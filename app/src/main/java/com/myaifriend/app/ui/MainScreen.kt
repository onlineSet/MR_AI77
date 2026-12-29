package com.myaifriend.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.FrontHand
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.myaifriend.app.ui.components.VoiceOrb
import com.myaifriend.app.ui.theme.AmberConnect
import com.myaifriend.app.ui.theme.EmeraldListen
import com.myaifriend.app.ui.theme.ObsidianBg
import com.myaifriend.app.ui.theme.RoseEnd
import com.myaifriend.app.ui.theme.SkyAccent
import com.myaifriend.app.ui.theme.SurfaceDark
import com.myaifriend.app.ui.theme.TextPrimary
import com.myaifriend.app.ui.theme.TextSecondary

@Composable
fun MainScreen(
    uiState: VoiceUiState,
    onStart: () -> Unit,
    onEnd: () -> Unit,
    onToggleMute: () -> Unit,
    onInterrupt: () -> Unit,
) {
    val statusColor = when (uiState.state) {
        VoiceState.CONNECTING, VoiceState.RECONNECTING -> AmberConnect
        VoiceState.LISTENING -> if (uiState.isMuted) TextSecondary else EmeraldListen
        VoiceState.SPEAKING -> SkyAccent
        VoiceState.ERROR -> RoseEnd
        VoiceState.IDLE -> TextSecondary
    }

    val statusText = when (uiState.state) {
        VoiceState.CONNECTING -> "Connecting"
        VoiceState.RECONNECTING -> "Reconnecting (${uiState.retryCount}/4)"
        VoiceState.LISTENING -> if (uiState.isMuted) "Connected · Muted" else "Connected"
        VoiceState.SPEAKING -> "Connected"
        VoiceState.ERROR -> "Disconnected"
        VoiceState.IDLE -> "Ready"
    }

    val headline = when (uiState.state) {
        VoiceState.CONNECTING -> "Connecting…"
        VoiceState.RECONNECTING -> "Reconnecting…"
        VoiceState.SPEAKING -> "Speaking"
        VoiceState.LISTENING -> if (uiState.isMuted) "Microphone muted" else "Listening"
        VoiceState.ERROR -> "Unable to start"
        VoiceState.IDLE -> "Tap to talk"
    }

    val langLabel = when (uiState.detectedLanguage) {
        "bn" -> "বাংলা detected"
        "en" -> "English detected"
        "mixed" -> "Bangla & English detected"
        else -> "Auto Bangla / English"
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(Color(0xFF10223F), ObsidianBg),
                    radius = 1200f,
                )
            )
            .safeDrawingPadding()
            .padding(horizontal = 24.dp, vertical = 16.dp)
    ) {
        // Top header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "MR ai",
                color = TextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = if (uiState.coachMode) "English Coach" else "Casual",
                color = TextSecondary,
                fontSize = 12.sp,
            )
        }

        // Center voice orb stage
        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(statusColor)
                )
                Text(
                    text = if (uiState.isActive) "$statusText · ${formatDuration(uiState.durationSec)}" else statusText,
                    color = statusColor,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = langLabel,
                color = TextSecondary,
                fontSize = 12.sp,
            )

            Spacer(modifier = Modifier.height(12.dp))

            VoiceOrb(
                state = uiState.state,
                isMuted = uiState.isMuted,
                inputLevel = uiState.inputLevel,
                outputLevel = uiState.outputLevel,
                onTap = {
                    when {
                        !uiState.isActive -> onStart()
                        uiState.state == VoiceState.SPEAKING -> onInterrupt()
                        else -> onToggleMute()
                    }
                },
            )

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = headline,
                color = TextPrimary,
                fontSize = 26.sp,
                fontWeight = FontWeight.SemiBold,
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = if (uiState.state == VoiceState.SPEAKING) {
                    "Speak anytime to interrupt"
                } else {
                    "Speak naturally in Bangla or English"
                },
                color = TextSecondary,
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
            )

            uiState.errorMessage?.let { msg ->
                Spacer(modifier = Modifier.height(16.dp))
                Surface(
                    color = SurfaceDark,
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Text(
                        text = msg,
                        color = TextPrimary,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }

        // Bottom thumb-zone controls
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .padding(bottom = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (!uiState.isActive) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(
                        onClick = onStart,
                        modifier = Modifier
                            .size(76.dp)
                            .clip(CircleShape)
                            .background(SkyAccent),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Mic,
                            contentDescription = "Start Conversation",
                            tint = Color(0xFF04111D),
                            modifier = Modifier.size(34.dp),
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Start Conversation",
                        color = TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            } else {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(28.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = onToggleMute,
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(if (uiState.isMuted) Color.White else SurfaceDark),
                    ) {
                        Icon(
                            imageVector = if (uiState.isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                            contentDescription = if (uiState.isMuted) "Unmute" else "Mute",
                            tint = if (uiState.isMuted) ObsidianBg else TextPrimary,
                        )
                    }

                    IconButton(
                        onClick = onEnd,
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(RoseEnd),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CallEnd,
                            contentDescription = "End Conversation",
                            tint = Color.White,
                            modifier = Modifier.size(30.dp),
                        )
                    }

                    IconButton(
                        onClick = onInterrupt,
                        enabled = uiState.state == VoiceState.SPEAKING,
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(SurfaceDark),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FrontHand,
                            contentDescription = "Interrupt",
                            tint = if (uiState.state == VoiceState.SPEAKING) TextPrimary else TextSecondary.copy(alpha = 0.4f),
                        )
                    }
                }
            }
        }
    }
}

private fun formatDuration(seconds: Int): String {
    val mins = seconds / 60
    val secs = seconds % 60
    return "%02d:%02d".format(mins, secs)
}
