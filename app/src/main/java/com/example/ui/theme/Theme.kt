package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val ApexCricketColorScheme = darkColorScheme(
    primary = TurfEmerald,
    onPrimary = StadiumMidnight,
    primaryContainer = TurfEmeraldDark,
    onPrimaryContainer = TextPrimary,
    secondary = ChampionshipGold,
    onSecondary = StadiumMidnight,
    secondaryContainer = StadiumSurfaceElevated,
    onSecondaryContainer = ChampionshipGold,
    tertiary = BroadcastCyan,
    onTertiary = StadiumMidnight,
    background = StadiumMidnight,
    onBackground = TextPrimary,
    surface = StadiumNavyDeep,
    onSurface = TextPrimary,
    surfaceVariant = StadiumSurface,
    onSurfaceVariant = TextSecondary,
    error = CricketCrimson,
    onError = TextPrimary,
    outline = GlassBorder
)

val ApexShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun ApexCricketTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = ApexCricketColorScheme,
        typography = AppTypography,
        shapes = ApexShapes,
        content = content
    )
}
