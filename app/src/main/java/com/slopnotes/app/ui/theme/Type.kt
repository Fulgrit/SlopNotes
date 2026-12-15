package com.slopnotes.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.slopnotes.app.R

val AndikaFontFamily = FontFamily(
    Font(R.font.andika_regular, FontWeight.Normal),
    Font(R.font.andika_bold, FontWeight.Bold),
)

val Typography = Typography(
    bodyLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.5.sp,
    ),
)

fun buildTypography(dyslexiaMode: Boolean): Typography {
    if (!dyslexiaMode) return Typography
    val base = Typography
    fun TextStyle.forDyslexia(): TextStyle {
        val currentLetterSpacing = if (letterSpacing.isSp) letterSpacing.value else 0f
        val baseSizeSp = if (fontSize.isSp) fontSize.value else 16f
        return copy(
            fontFamily = AndikaFontFamily,
            letterSpacing = (currentLetterSpacing + 0.6f).sp,
            lineHeight = (baseSizeSp * 1.5f).sp,
            fontStyle = FontStyle.Normal,
        )
    }
    return Typography(
        displayLarge = base.displayLarge.forDyslexia(),
        displayMedium = base.displayMedium.forDyslexia(),
        displaySmall = base.displaySmall.forDyslexia(),
        headlineLarge = base.headlineLarge.forDyslexia(),
        headlineMedium = base.headlineMedium.forDyslexia(),
        headlineSmall = base.headlineSmall.forDyslexia(),
        titleLarge = base.titleLarge.forDyslexia(),
        titleMedium = base.titleMedium.forDyslexia(),
        titleSmall = base.titleSmall.forDyslexia(),
        bodyLarge = base.bodyLarge.forDyslexia(),
        bodyMedium = base.bodyMedium.forDyslexia(),
        bodySmall = base.bodySmall.forDyslexia(),
        labelLarge = base.labelLarge.forDyslexia(),
        labelMedium = base.labelMedium.forDyslexia(),
        labelSmall = base.labelSmall.forDyslexia(),
    )
}
