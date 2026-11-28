package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val SolPayColorScheme = darkColorScheme(
    primary = SolPurple,
    onPrimary = TextPrimary,
    primaryContainer = SolPurpleDeep,
    onPrimaryContainer = TextLavender,
    secondary = SolLavender,
    onSecondary = VoidBlack,
    secondaryContainer = ElevatedVaultCard,
    onSecondaryContainer = TextLavender,
    tertiary = SolMintAccent,
    onTertiary = VoidBlack,
    tertiaryContainer = ElevatedVaultCard,
    onTertiaryContainer = SolMintAccent,
    background = VoidBlack,
    onBackground = TextPrimary,
    surface = DeepVaultCard,
    onSurface = TextPrimary,
    surfaceVariant = ElevatedVaultCard,
    onSurfaceVariant = TextLavender,
    outline = VaultBorder,
    outlineVariant = VaultBorderBright,
    error = ErrorPinkPurple,
    onError = VoidBlack,
    errorContainer = ErrorContainerPlum,
    onErrorContainer = ErrorPinkPurple
)

private val SolPayLightColorScheme = lightColorScheme(
    primary = Color(0xFF7E22CE),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE9D5FF),
    onPrimaryContainer = Color(0xFF3B0764),
    secondary = Color(0xFF9333EA),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFF3E8FF),
    onSecondaryContainer = Color(0xFF4C1D95),
    tertiary = Color(0xFF0D9488),
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFF8F7FC),
    onBackground = Color(0xFF1E102F),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1E102F),
    surfaceVariant = Color(0xFFEFEAF5),
    onSurfaceVariant = Color(0xFF4A3B5C),
    outline = Color(0xFFD8C8E6),
    outlineVariant = Color(0xFFB89DCF),
    error = Color(0xFFDC2626),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF991B1B)
)

val SolPayShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun SolPayTheme(
    isDarkMode: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (isDarkMode) SolPayColorScheme else SolPayLightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = SolPayTypography,
        shapes = SolPayShapes,
        content = content
    )
}
