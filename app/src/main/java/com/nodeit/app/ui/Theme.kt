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

private val Blush = Color(0xFFFFE1E6)
private val Paper = Color(0xFFFFF7F8)
private val Plum = Color(0xFF3B0D24)
private val Tomato = Color(0xFFD92D3F)
private val Cobalt = Color(0xFF3D4FE0)

// Primary is always "you" and secondary is always "your partner".
private val Colors = lightColorScheme(
    primary = Tomato,
    onPrimary = Color.White,
    secondary = Cobalt,
    onSecondary = Color.White,
    secondaryContainer = Plum,
    onSecondaryContainer = Color.White,
    background = Blush,
    onBackground = Plum,
    surface = Paper,
    onSurface = Plum,
    surfaceVariant = Color(0xFFF7C6D0),
    onSurfaceVariant = Color(0xFF76394F),
    surfaceContainerLow = Paper,
    surfaceContainer = Paper,
    surfaceContainerHigh = Paper,
    surfaceContainerHighest = Color(0xFFF7C6D0),
    outline = Color(0xFFB06A80),
    outlineVariant = Color(0xFFE9A9B8),
    inverseSurface = Plum,
    inverseOnSurface = Blush,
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
