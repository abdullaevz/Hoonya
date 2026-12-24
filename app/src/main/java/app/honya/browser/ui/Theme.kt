package app.honya.browser.ui

import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.LocalActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import app.honya.browser.data.ThemeChoice

// The lowest container is the color of cards, which lie on a slightly darker background.
private val Light = lightColorScheme(
    primary = Color(0xFF4F2B87),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE4D7F8),
    onPrimaryContainer = Color(0xFF23103A),
    secondary = Color(0xFF645A70),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE9DFF6),
    onSecondaryContainer = Color(0xFF2B1F3D),
    tertiary = Color(0xFFA83A26),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFD9D0),
    onTertiaryContainer = Color(0xFF5C1609),
    background = Color(0xFFF0ECF6),
    onBackground = Color(0xFF1E1A24),
    surface = Color(0xFFFAF7FE),
    onSurface = Color(0xFF1E1A24),
    surfaceVariant = Color(0xFFE3DDEA),
    onSurfaceVariant = Color(0xFF4B4554),
    surfaceContainerLowest = Color(0xFFFFFCFF),
    surfaceContainerLow = Color(0xFFF6F2FB),
    surfaceContainer = Color(0xFFF0ECF6),
    surfaceContainerHigh = Color(0xFFEAE5F1),
    surfaceContainerHighest = Color(0xFFE3DDEA),
    outline = Color(0xFF7A7285),
    outlineVariant = Color(0xFFCBC3D6),
    inverseSurface = Color(0xFF332E3A),
    inverseOnSurface = Color(0xFFF5EFFB),
    inversePrimary = Color(0xFFCBB3F2),
    error = Color(0xFFB3261E),
)

private val Dark = darkColorScheme(
    primary = Color(0xFFCBB3F2),
    onPrimary = Color(0xFF331366),
    primaryContainer = Color(0xFF4F2B87),
    onPrimaryContainer = Color(0xFFEDE0FF),
    secondary = Color(0xFFCDC1DB),
    onSecondary = Color(0xFF352B43),
    secondaryContainer = Color(0xFF43364F),
    onSecondaryContainer = Color(0xFFE9DFF6),
    tertiary = Color(0xFFFFB4A4),
    onTertiary = Color(0xFF5C1609),
    tertiaryContainer = Color(0xFF8A3322),
    onTertiaryContainer = Color(0xFFFFDCD4),
    background = Color(0xFF130B1D),
    onBackground = Color(0xFFE8E1EE),
    surface = Color(0xFF1A1125),
    onSurface = Color(0xFFE8E1EE),
    surfaceVariant = Color(0xFF3C3348),
    onSurfaceVariant = Color(0xFFCBC3D6),
    surfaceContainerLowest = Color(0xFF231831),
    surfaceContainerLow = Color(0xFF231831),
    surfaceContainer = Color(0xFF291E38),
    surfaceContainerHigh = Color(0xFF2E233E),
    surfaceContainerHighest = Color(0xFF3A2E4B),
    outline = Color(0xFF958C9F),
    outlineVariant = Color(0xFF4A4157),
    inverseSurface = Color(0xFFE8E1EE),
    inverseOnSurface = Color(0xFF332E3A),
    inversePrimary = Color(0xFF4F2B87),
    error = Color(0xFFF2B8B5),
)

private fun ColorScheme.isDark() = background.luminance() < 0.5f

/** A large chosen card. The dark primary color would be too bright on an area of that size. */
internal val ColorScheme.picked get() = if (isDark()) primaryContainer else primary
internal val ColorScheme.onPicked get() = if (isDark()) onPrimaryContainer else onPrimary

private val Type = Typography(
    headlineLarge = TextStyle(fontSize = 32.sp, lineHeight = 40.sp, fontWeight = FontWeight.Bold),
    headlineMedium = TextStyle(fontSize = 28.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold),
    headlineSmall = TextStyle(fontSize = 24.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold),
    titleLarge = TextStyle(fontSize = 22.sp, lineHeight = 28.sp),
    titleMedium = TextStyle(fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold),
    titleSmall = TextStyle(fontSize = 17.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium),
    labelMedium = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium),
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun HonyaTheme(choice: ThemeChoice, content: @Composable () -> Unit) {
    val dark = when (choice) {
        ThemeChoice.System -> isSystemInDarkTheme()
        ThemeChoice.Light -> false
        ThemeChoice.Dark -> true
    }
    val activity = LocalActivity.current as? ComponentActivity
    LaunchedEffect(dark) {
        // The clock and the gesture bar have to stay readable when the app and the phone differ.
        val bars = SystemBarStyle.auto(Color.Transparent.toArgb(), Color.Transparent.toArgb()) { dark }
        activity?.enableEdgeToEdge(bars, bars)
    }
    MaterialExpressiveTheme(
        colorScheme = if (dark) Dark else Light,
        motionScheme = MotionScheme.expressive(),
        typography = Type,
        content = content,
    )
}
