package com.fliq.app.ui.theme

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.fliq.app.R

/** Same typeface as the app icon. Used only for the wordmark, page titles and big numbers. */
val Gloock = FontFamily(Font(R.font.gloock))

val Hanken = FontFamily(
    Font(R.font.hanken_grotesk_regular, FontWeight.Normal),
    Font(R.font.hanken_grotesk_medium, FontWeight.Medium),
    Font(R.font.hanken_grotesk_semibold, FontWeight.SemiBold)
)

object FliqType {
    val wordmark = TextStyle(fontFamily = Gloock, fontSize = 30.sp, lineHeight = 36.sp)
    val title = TextStyle(fontFamily = Gloock, fontSize = 36.sp, lineHeight = 42.sp, letterSpacing = (-0.01).em)
    val number = TextStyle(fontFamily = Gloock, letterSpacing = (-0.02).em)

    val lead = TextStyle(
        fontFamily = Hanken, fontWeight = FontWeight.SemiBold,
        fontSize = 21.sp, lineHeight = 27.sp, letterSpacing = (-0.012).em,
        lineBreak = LineBreak.Heading
    )
    val row = TextStyle(
        fontFamily = Hanken, fontWeight = FontWeight.SemiBold,
        fontSize = 17.sp, lineHeight = 23.sp, letterSpacing = (-0.006).em
    )
    val body = TextStyle(fontFamily = Hanken, fontSize = 16.sp, lineHeight = 25.sp)
    val note = TextStyle(fontFamily = Hanken, fontSize = 14.sp, lineHeight = 20.sp)
    val tick = TextStyle(
        fontFamily = Hanken, fontWeight = FontWeight.Medium,
        fontSize = 12.sp, lineHeight = 16.sp
    )
}
