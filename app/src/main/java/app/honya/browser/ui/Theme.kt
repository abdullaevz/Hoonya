package app.honya.browser.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

// The blue is the pencil manga artists sketch with before inking; the rest is paper and ink.
private val Light = lightColorScheme(
    primary = Color(0xFF1B5E93),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCFE5F5),
    onPrimaryContainer = Color(0xFF0B3353),
    secondaryContainer = Color(0xFFCFE5F5),
    onSecondaryContainer = Color(0xFF0B3353),
    background = Color(0xFFF6F8F9),
    onBackground = Color(0xFF14191D),
    surface = Color(0xFFF6F8F9),
    onSurface = Color(0xFF14191D),
    onSurfaceVariant = Color(0xFF505B64),
    surfaceContainerLow = Color(0xFFFFFFFF),
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceContainerHigh = Color(0xFFE6EBEE),
    surfaceContainerHighest = Color(0xFFDDE4E8),
    outline = Color(0xFF75818A),
    outlineVariant = Color(0xFFD5DCE1),
    error = Color(0xFFB3261E),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF8CC7EE),
    onPrimary = Color(0xFF06283F),
    primaryContainer = Color(0xFF153E5C),
    onPrimaryContainer = Color(0xFFD3E9F8),
    secondaryContainer = Color(0xFF153E5C),
    onSecondaryContainer = Color(0xFFD3E9F8),
    background = Color(0xFF101417),
    onBackground = Color(0xFFE4E9EC),
    surface = Color(0xFF101417),
    onSurface = Color(0xFFE4E9EC),
    onSurfaceVariant = Color(0xFFA3AFB7),
    surfaceContainerLow = Color(0xFF171C20),
    surfaceContainer = Color(0xFF171C20),
    surfaceContainerHigh = Color(0xFF222A2F),
    surfaceContainerHighest = Color(0xFF2B343A),
    outline = Color(0xFF7D8A93),
    outlineVariant = Color(0xFF2B343A),
    error = Color(0xFFF2B8B5),
)

private val Type = Typography(
    headlineMedium = TextStyle(fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.015).em),
    headlineSmall = TextStyle(fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.01).em),
    titleMedium = TextStyle(fontSize = 17.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    labelLarge = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold),
)

@Composable
fun HonyaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) Dark else Light,
        typography = Type,
        content = content,
    )
}
