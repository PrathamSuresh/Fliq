package com.fliq.app.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

/**
 * FLIQ's palette. Everything is black, white or metal, so the two real colours
 * always mean something: [ad] marks sponsored Reels, [over] marks going past the limit.
 */
@Immutable
data class FliqColors(
    val page: Color,        // screen background
    val ink: Color,         // main text, switched-on controls
    val inkMuted: Color,    // secondary text
    val line: Color,        // hairlines, switched-off controls
    val sheet: Color,       // settings and limit sheets
    val ad: Color,
    val over: Color
)

val DarkColors = FliqColors(
    page = Color(0xFF000000),
    ink = Color(0xFFF3F3F5),
    inkMuted = Color(0xFF9A9AA1),
    line = Color(0xFF2A2A2E),
    sheet = Color(0xFF141416),
    ad = Color(0xFFFFC233),
    over = Color(0xFFFF5145)
)

val LightColors = FliqColors(
    page = Color(0xFFE4E5E8),
    ink = Color(0xFF09090A),
    inkMuted = Color(0xFF5A5C64),
    line = Color(0xFFC6C8CE),
    sheet = Color(0xFFF1F2F4),
    ad = Color(0xFFD99100),
    over = Color(0xFFC9241A)
)

/** Blends two palettes, so switching theme fades like a light being dimmed. */
fun mix(from: FliqColors, to: FliqColors, amount: Float) = FliqColors(
    page = lerp(from.page, to.page, amount),
    ink = lerp(from.ink, to.ink, amount),
    inkMuted = lerp(from.inkMuted, to.inkMuted, amount),
    line = lerp(from.line, to.line, amount),
    sheet = lerp(from.sheet, to.sheet, amount),
    ad = lerp(from.ad, to.ad, amount),
    over = lerp(from.over, to.over, amount)
)
