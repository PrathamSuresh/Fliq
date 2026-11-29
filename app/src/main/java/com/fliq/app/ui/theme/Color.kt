package com.fliq.app.ui.theme

import androidx.compose.ui.graphics.Color

// Light mode: green and white
val LightBackground = Color(0xFFF3F3F3)       // page background (light grey)
val LightCard = Color(0xFFFFFFFF)             // cards
val LightGreen = Color(0xFF6EE77E)            // bars, buttons, switches
val LightGreenSoft = Color(0xFFB3FBAE)        // Today card
val LightOnGreen = Color(0xFF10200F)          // text/icons on green
val LightText = Color(0xFF1A1A1A)             // main text
val LightTextMuted = Color(0xFF8E9399)        // secondary text
val LightDivider = Color(0xFFE6E6E6)          // lines between rows

// Dark mode fallback for phones older than Android 12
// (Android 12+ uses the phone's own dark colours, the current look)
val DarkBlue = Color(0xFFA8C7FA)
val DarkBlueContainer = Color(0xFF0842A0)
val DarkOnBlueContainer = Color(0xFFD3E3FD)
