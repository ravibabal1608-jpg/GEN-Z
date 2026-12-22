package com.example.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// Sophisticated black & white luxury palette
val VibeWhite = Color(0xFFFFFFFF)
val VibePearl = Color(0xFFFAFAFC)
val VibeOffWhite = Color(0xFFF3F3F6)
val VibeLightHairline = Color(0xFFE8E8ED)
val VibeLightMuted = Color(0xFF71717A)

val VibeBlack = Color(0xFF000000)
val VibeObsidian = Color(0xFF09090D)
val VibeDarkSurface = Color(0xFF131318)
val VibeDarkElevated = Color(0xFF1C1C23)
val VibeDarkHairline = Color(0xFF26262F)
val VibeDarkMuted = Color(0xFFA1A1AA)

// Signature Vibe accent spectrum (used with restraint)
val VibeAccentPink = Color(0xFFFF2D55)
val VibeAccentOrange = Color(0xFFFF6B2B)
val VibeAccentPurple = Color(0xFFA855F7)
val VibeAccentIndigo = Color(0xFF6366F1)

val VibeVerifiedBlue = Color(0xFF0095F6)
val VibeOnlineGreen = Color(0xFF22C55E)
val VibeDangerRed = Color(0xFFEF4444)

val VibeStoryGradient = listOf(VibeAccentPink, VibeAccentOrange, VibeAccentPurple)
val VibeCloseFriendsGradient = listOf(Color(0xFF22C55E), Color(0xFF06B6D4))
val VibePrimaryGradient = Brush.linearGradient(
    colors = listOf(Color(0xFFFF2D55), Color(0xFFFF6B2B), Color(0xFFA855F7))
)
val VibeStoryBrush = Brush.sweepGradient(
    colors = listOf(VibeAccentPink, VibeAccentOrange, VibeAccentPurple, VibeAccentPink)
)
val VibeDarkCardGradient = Brush.verticalGradient(
    colors = listOf(Color(0xFF16161E), Color(0xFF0E0E14))
)
val VibeLightCardGradient = Brush.verticalGradient(
    colors = listOf(Color(0xFFFFFFFF), Color(0xFFF7F7FA))
)

// Backwards-compatible aliases
val VibeLightBorder = VibeLightHairline
val VibeDarkBorder = VibeDarkHairline
