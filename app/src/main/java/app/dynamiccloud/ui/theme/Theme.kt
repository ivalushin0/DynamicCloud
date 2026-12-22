package app.dynamiccloud.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Typography
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.DeviceFontFamilyName
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight

/** Google Sans for Display, Headline and Title roles (Android 16 system typography). */
val GoogleSansDisplay = FontFamily(
    Font(DeviceFontFamilyName("google-sans"), FontWeight.Normal),
    Font(DeviceFontFamilyName("google-sans-medium"), FontWeight.Medium),
    Font(DeviceFontFamilyName("google-sans-medium"), FontWeight.SemiBold),
    Font(DeviceFontFamilyName("google-sans-bold"), FontWeight.Bold),
)

/** Google Sans Text for Body and Label roles (Android 16 system typography). */
val GoogleSansText = FontFamily(
    Font(DeviceFontFamilyName("google-sans-text"), FontWeight.Normal),
    Font(DeviceFontFamilyName("google-sans-text-medium"), FontWeight.Medium),
    Font(DeviceFontFamilyName("google-sans-text-medium"), FontWeight.SemiBold),
    Font(DeviceFontFamilyName("google-sans-text-bold"), FontWeight.Bold),
)

private fun TextStyle.withFont(font: FontFamily) = copy(fontFamily = font)

private val Base = Typography()

/** Material 3 type scale in Google Sans Display & Text, as in Pixel / Android 16 system UI. */
val IslandTypography = Typography(
    displayLarge = Base.displayLarge.withFont(GoogleSansDisplay),
    displayMedium = Base.displayMedium.withFont(GoogleSansDisplay),
    displaySmall = Base.displaySmall.withFont(GoogleSansDisplay),
    headlineLarge = Base.headlineLarge.withFont(GoogleSansDisplay),
    headlineMedium = Base.headlineMedium.withFont(GoogleSansDisplay),
    headlineSmall = Base.headlineSmall.withFont(GoogleSansDisplay),
    titleLarge = Base.titleLarge.withFont(GoogleSansDisplay),
    titleMedium = Base.titleMedium.withFont(GoogleSansDisplay),
    titleSmall = Base.titleSmall.withFont(GoogleSansDisplay),
    bodyLarge = Base.bodyLarge.withFont(GoogleSansText),
    bodyMedium = Base.bodyMedium.withFont(GoogleSansText),
    bodySmall = Base.bodySmall.withFont(GoogleSansText),
    labelLarge = Base.labelLarge.withFont(GoogleSansText),
    labelMedium = Base.labelMedium.withFont(GoogleSansText),
    labelSmall = Base.labelSmall.withFont(GoogleSansText),
    // Expressive emphasized styles (Live Activity titles and values) in the same system fonts.
    displayLargeEmphasized = Base.displayLargeEmphasized.withFont(GoogleSansDisplay),
    displayMediumEmphasized = Base.displayMediumEmphasized.withFont(GoogleSansDisplay),
    displaySmallEmphasized = Base.displaySmallEmphasized.withFont(GoogleSansDisplay),
    headlineLargeEmphasized = Base.headlineLargeEmphasized.withFont(GoogleSansDisplay),
    headlineMediumEmphasized = Base.headlineMediumEmphasized.withFont(GoogleSansDisplay),
    headlineSmallEmphasized = Base.headlineSmallEmphasized.withFont(GoogleSansDisplay),
    titleLargeEmphasized = Base.titleLargeEmphasized.withFont(GoogleSansDisplay),
    titleMediumEmphasized = Base.titleMediumEmphasized.withFont(GoogleSansDisplay),
    titleSmallEmphasized = Base.titleSmallEmphasized.withFont(GoogleSansDisplay),
    bodyLargeEmphasized = Base.bodyLargeEmphasized.withFont(GoogleSansText),
    bodyMediumEmphasized = Base.bodyMediumEmphasized.withFont(GoogleSansText),
    bodySmallEmphasized = Base.bodySmallEmphasized.withFont(GoogleSansText),
    labelLargeEmphasized = Base.labelLargeEmphasized.withFont(GoogleSansText),
    labelMediumEmphasized = Base.labelMediumEmphasized.withFont(GoogleSansText),
    labelSmallEmphasized = Base.labelSmallEmphasized.withFont(GoogleSansText),
)

/** Material 3 Expressive with the wallpaper (Material You) colours and Google's expressive motion. */
@Composable
fun DynamicCloudTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val context = LocalContext.current
    MaterialExpressiveTheme(
        colorScheme = if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context),
        motionScheme = MotionScheme.expressive(),
        typography = IslandTypography,
        content = content,
    )
}
