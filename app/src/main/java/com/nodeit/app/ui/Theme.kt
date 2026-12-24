package com.nodeit.app.ui

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import com.nodeit.app.R

private val Mist = Color(0xFFF3F2F8)
private val Ink = Color(0xFF004042)
private val Teal = Color(0xFF0B8574)
private val BrightTeal = Color(0xFF1AC6B1)
private val Pink = Color(0xFFE0007A)
private val PaleTeal = Color(0xFFCDEFEB)

// Teal is always "you" and pink is always "your partner".
private val Colors = lightColorScheme(
    primary = Teal,
    onPrimary = Color.White,
    secondary = Pink,
    onSecondary = Color.White,
    secondaryContainer = BrightTeal,
    onSecondaryContainer = Ink,
    background = Mist,
    onBackground = Ink,
    surface = Color.White,
    onSurface = Ink,
    surfaceVariant = PaleTeal,
    onSurfaceVariant = Color(0xFF4A6B6D),
    surfaceContainerLow = Color.White,
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color.White,
    surfaceContainerHighest = PaleTeal,
    outline = Color(0xFF7FA3A3),
    outlineVariant = Color(0xFFA9DDD7),
    inverseSurface = Ink,
    inverseOnSurface = Color.White,
)

@OptIn(ExperimentalTextApi::class)
private fun baloo(weight: FontWeight) =
    Font(R.font.baloo2, weight, variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)))

private val Baloo = FontFamily(baloo(FontWeight.SemiBold), baloo(FontWeight.Bold))

private fun TextStyle.inBaloo(weight: FontWeight = FontWeight.SemiBold) = copy(fontFamily = Baloo, fontWeight = weight)

private val NodeItTypography = Typography().run {
    copy(
        headlineLarge = headlineLarge.inBaloo(FontWeight.Bold).copy(letterSpacing = (-0.02).em),
        headlineSmall = headlineSmall.inBaloo(FontWeight.Bold),
        titleLarge = titleLarge.inBaloo(FontWeight.Bold),
        titleMedium = titleMedium.inBaloo(),
        labelLarge = labelLarge.inBaloo(),
        labelMedium = labelMedium.inBaloo(),
        labelSmall = labelSmall.inBaloo(),
    )
}

@Composable
fun NodeItTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Colors, typography = NodeItTypography) {
        // Text and icons outside a Surface would otherwise be plain black.
        CompositionLocalProvider(LocalContentColor provides Colors.onBackground, content = content)
    }
}
