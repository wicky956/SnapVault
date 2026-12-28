package app.snapvault.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.snapvault.R

private val Light = lightColorScheme(
    primary = Color(0xFF0B5A3C),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCFE4D8),
    onPrimaryContainer = Color(0xFF0B3F2B),
    secondaryContainer = Color(0xFFDDEBE2),
    onSecondaryContainer = Color(0xFF0B3F2B),
    background = Color(0xFFFAF8F1),
    onBackground = Color(0xFF10231B),
    surface = Color(0xFFFAF8F1),
    onSurface = Color(0xFF10231B),
    surfaceVariant = Color(0xFFE7E5DA),
    onSurfaceVariant = Color(0xFF4F6159),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color.White,
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color.White,
    surfaceContainerHighest = Color(0xFFE7E5DA),
    outline = Color(0xFF7E8F86),
    outlineVariant = Color(0xFFDDDED3),
    error = Color(0xFFB3261E),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF8FE0B6),
    onPrimary = Color(0xFF07291B),
    primaryContainer = Color(0xFF0F4A33),
    onPrimaryContainer = Color(0xFFDDF5E7),
    secondaryContainer = Color(0xFF1D3A2D),
    onSecondaryContainer = Color(0xFFDDF5E7),
    background = Color(0xFF0B1410),
    onBackground = Color(0xFFE6EFE9),
    surface = Color(0xFF0B1410),
    onSurface = Color(0xFFE6EFE9),
    surfaceVariant = Color(0xFF22302A),
    onSurfaceVariant = Color(0xFFA7B8AF),
    surfaceContainerLowest = Color(0xFF14201A),
    surfaceContainerLow = Color(0xFF14201A),
    surfaceContainer = Color(0xFF14201A),
    surfaceContainerHigh = Color(0xFF1B2A23),
    surfaceContainerHighest = Color(0xFF22302A),
    outline = Color(0xFF6F8278),
    outlineVariant = Color(0xFF2B3B33),
)

/** Bricolage Grotesque carries titles, buttons and labels. Longer text stays in the phone's font. */
@OptIn(ExperimentalTextApi::class)
private val Bricolage = FontFamily(
    listOf(FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold).map { weight ->
        Font(R.font.bricolage, weight, variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)))
    },
)

private val Type = Typography().run {
    fun TextStyle.ours() = copy(fontFamily = Bricolage, letterSpacing = 0.sp)
    copy(
        displayMedium = displayMedium.ours(), headlineMedium = headlineMedium.ours(), headlineSmall = headlineSmall.ours(),
        titleLarge = titleLarge.ours(), titleMedium = titleMedium.ours(), titleSmall = titleSmall.ours(),
        labelLarge = labelLarge.ours(), labelMedium = labelMedium.ours(),
    )
}

private val RoundShapes = Shapes(small = RoundedCornerShape(12.dp), medium = RoundedCornerShape(20.dp), large = RoundedCornerShape(26.dp))

@Composable
fun SnapVaultTheme(content: @Composable () -> Unit) =
    MaterialTheme(if (isSystemInDarkTheme()) Dark else Light, shapes = RoundShapes, typography = Type, content = content)
