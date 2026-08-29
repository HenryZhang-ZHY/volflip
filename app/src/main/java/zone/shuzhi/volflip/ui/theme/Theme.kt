package zone.shuzhi.volflip.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

val Ink = Color(0xFF171820)
val Paper = Color(0xFFF8F6F0)
val PaperDark = Color(0xFF111218)
val ElectricIndigo = Color(0xFF5C5CE2)
val SoftIndigo = Color(0xFFE5E4FF)
val Coral = Color(0xFFFF665F)
val Mint = Color(0xFF32B88A)
val Muted = Color(0xFF676874)

private val LightColors = lightColorScheme(
    primary = ElectricIndigo,
    onPrimary = Color.White,
    primaryContainer = SoftIndigo,
    onPrimaryContainer = Color(0xFF24235B),
    secondary = Coral,
    onSecondary = Color.White,
    tertiary = Mint,
    background = Paper,
    onBackground = Ink,
    surface = Color(0xFFFFFDF8),
    onSurface = Ink,
    surfaceVariant = Color(0xFFECEAE4),
    onSurfaceVariant = Muted,
    outline = Color(0xFF7A7A84),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFBEBDFF),
    onPrimary = Color(0xFF26255F),
    primaryContainer = Color(0xFF3F3E91),
    secondary = Color(0xFFFFB3AE),
    tertiary = Color(0xFF78DCB6),
    background = PaperDark,
    onBackground = Color(0xFFF1F0F7),
    surface = Color(0xFF1A1B22),
    onSurface = Color(0xFFF1F0F7),
    surfaceVariant = Color(0xFF292A33),
    onSurfaceVariant = Color(0xFFC7C5CF),
)

@Composable
fun VolflipTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colors = if (darkTheme) DarkColors else LightColors
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                @Suppress("DEPRECATION")
                window.statusBarColor = Color.Transparent.toArgb()
            }
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !darkTheme
        }
    }
    MaterialTheme(
        colorScheme = colors,
        typography = VolflipTypography,
        content = content,
    )
}
