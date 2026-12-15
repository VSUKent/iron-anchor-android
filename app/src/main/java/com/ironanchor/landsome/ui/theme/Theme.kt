package com.ironanchor.landsome.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val LandsomeLightColorScheme = lightColorScheme(
    primary = LandsomeBrand,
    onPrimary = Color.White,
    primaryContainer = LandsomeCream,
    onPrimaryContainer = LandsomeInk,
    secondary = LandsomeAmber,
    onSecondary = Color.White,
    secondaryContainer = LandsomeAmberWash,
    onSecondaryContainer = LandsomeAmber,
    tertiary = LandsomeSandstone,
    onTertiary = LandsomeInk,
    background = LandsomePaper,
    onBackground = LandsomeInk,
    surface = LandsomeCard,
    onSurface = LandsomeInk,
    surfaceVariant = LandsomeCreamLight,
    onSurfaceVariant = LandsomeInkSoft,
    outline = LandsomeLine,
    outlineVariant = LandsomeLine,
    inverseSurface = LandsomeInk,
    inverseOnSurface = Color.White,
    error = LandsomeDanger,
    onError = Color.White,
    errorContainer = LandsomeDangerWash,
    onErrorContainer = LandsomeDanger,
)

private val LandsomeDarkColorScheme = darkColorScheme(
    primary = LandsomeDarkPrimary,
    onPrimary = LandsomeDarkOnPrimary,
    primaryContainer = LandsomeDarkPrimaryContainer,
    onPrimaryContainer = LandsomeDarkOnPrimaryContainer,
    secondary = LandsomeDarkAmber,
    onSecondary = LandsomeDarkOnPrimary,
    secondaryContainer = LandsomeDarkAmberWash,
    onSecondaryContainer = LandsomeDarkAmber,
    tertiary = LandsomeSandstone,
    onTertiary = LandsomeDarkOnPrimary,
    background = LandsomeDarkBackground,
    onBackground = LandsomeDarkInk,
    surface = LandsomeDarkSurface,
    onSurface = LandsomeDarkInk,
    surfaceVariant = LandsomeDarkSurfaceVariant,
    onSurfaceVariant = LandsomeDarkInkSoft,
    outline = LandsomeDarkLine,
    outlineVariant = LandsomeDarkLine,
    inverseSurface = LandsomeCream,
    inverseOnSurface = LandsomeInk,
    error = LandsomeDarkDanger,
    onError = LandsomeDarkOnPrimary,
    errorContainer = LandsomeDarkDangerWash,
    onErrorContainer = LandsomeDarkDanger,
)

@Composable
fun LandsomeTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }

        darkTheme -> LandsomeDarkColorScheme
        else -> LandsomeLightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content,
    )
}
