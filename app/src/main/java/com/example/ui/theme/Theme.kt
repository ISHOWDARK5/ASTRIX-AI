package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class AstrixExtendedColors(
    val sidebar: Color,
    val card: Color,
    val cardElevated: Color,
    val border: Color,
    val codeBackground: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val success: Color,
    val warning: Color,
    val info: Color,
    val isDark: Boolean,
)

val LocalAstrixColors = staticCompositionLocalOf {
    AstrixExtendedColors(
        sidebar = AstrixDarkSidebar,
        card = AstrixDarkCard,
        cardElevated = AstrixDarkCardElevated,
        border = AstrixDarkBorder,
        codeBackground = AstrixDarkCodeBg,
        textPrimary = AstrixDarkTextMain,
        textSecondary = AstrixDarkTextSecondary,
        success = AstrixSuccessDark,
        warning = AstrixWarningDark,
        info = AstrixInfoDark,
        isDark = true,
    )
}

private val AstrixDarkColorScheme = darkColorScheme(
    primary = AstrixDarkPrimary,
    onPrimary = AstrixDarkOnPrimary,
    primaryContainer = AstrixDarkPrimaryContainer,
    onPrimaryContainer = AstrixDarkPrimary,
    secondary = AstrixDarkTextSecondary,
    onSecondary = AstrixDarkBackground,
    secondaryContainer = AstrixDarkCardElevated,
    onSecondaryContainer = AstrixDarkTextMain,
    tertiary = AstrixInfoDark,
    background = AstrixDarkBackground,
    onBackground = AstrixDarkTextMain,
    surface = AstrixDarkBackground,
    onSurface = AstrixDarkTextMain,
    surfaceVariant = AstrixDarkCard,
    onSurfaceVariant = AstrixDarkTextSecondary,
    surfaceContainerLow = AstrixDarkSidebar,
    surfaceContainer = AstrixDarkCard,
    surfaceContainerHigh = AstrixDarkCardElevated,
    outline = AstrixDarkBorder,
    outlineVariant = AstrixDarkBorder,
    error = AstrixErrorDark,
    onError = AstrixDarkBackground,
)

private val AstrixLightColorScheme = lightColorScheme(
    primary = AstrixLightPrimary,
    onPrimary = AstrixLightOnPrimary,
    primaryContainer = AstrixLightPrimaryContainer,
    onPrimaryContainer = AstrixLightPrimary,
    secondary = AstrixLightTextSecondary,
    onSecondary = AstrixLightCard,
    secondaryContainer = AstrixLightCardElevated,
    onSecondaryContainer = AstrixLightTextMain,
    tertiary = AstrixInfoLight,
    background = AstrixLightBackground,
    onBackground = AstrixLightTextMain,
    surface = AstrixLightBackground,
    onSurface = AstrixLightTextMain,
    surfaceVariant = AstrixLightCard,
    onSurfaceVariant = AstrixLightTextSecondary,
    surfaceContainerLow = AstrixLightSidebar,
    surfaceContainer = AstrixLightCard,
    surfaceContainerHigh = AstrixLightCardElevated,
    outline = AstrixLightBorder,
    outlineVariant = AstrixLightBorder,
    error = AstrixErrorLight,
    onError = Color.White,
)

val AstrixShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

object AstrixTheme {
    val colors: AstrixExtendedColors
        @Composable
        get() = LocalAstrixColors.current
}

@Composable
fun AstrixAiTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) AstrixDarkColorScheme else AstrixLightColorScheme
    val extendedColors = if (darkTheme) {
        AstrixExtendedColors(
            sidebar = AstrixDarkSidebar,
            card = AstrixDarkCard,
            cardElevated = AstrixDarkCardElevated,
            border = AstrixDarkBorder,
            codeBackground = AstrixDarkCodeBg,
            textPrimary = AstrixDarkTextMain,
            textSecondary = AstrixDarkTextSecondary,
            success = AstrixSuccessDark,
            warning = AstrixWarningDark,
            info = AstrixInfoDark,
            isDark = true,
        )
    } else {
        AstrixExtendedColors(
            sidebar = AstrixLightSidebar,
            card = AstrixLightCard,
            cardElevated = AstrixLightCardElevated,
            border = AstrixLightBorder,
            codeBackground = AstrixLightCodeBg,
            textPrimary = AstrixLightTextMain,
            textSecondary = AstrixLightTextSecondary,
            success = AstrixSuccessLight,
            warning = AstrixWarningLight,
            info = AstrixInfoLight,
            isDark = false,
        )
    }

    CompositionLocalProvider(LocalAstrixColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AstrixTypography,
            shapes = AstrixShapes,
            content = content,
        )
    }
}
