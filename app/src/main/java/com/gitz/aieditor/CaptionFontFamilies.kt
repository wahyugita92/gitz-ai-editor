package com.gitz.aieditor

import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight

fun CaptionFontPreset.androidFontRes(): Int = when (this) {
    CaptionFontPreset.POPPINS_SEMIBOLD -> R.font.poppins_semibold
    CaptionFontPreset.MONTSERRAT -> R.font.montserrat_variable
    CaptionFontPreset.INTER -> R.font.inter_variable
    CaptionFontPreset.ROBOTO_CONDENSED -> R.font.roboto_condensed_variable
}

fun CaptionFontPreset.composeFontFamily(): FontFamily = FontFamily(
    Font(androidFontRes(), weight = FontWeight.SemiBold)
)
