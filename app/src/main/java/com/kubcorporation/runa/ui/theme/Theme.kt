package com.kubcorporation.runa.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.kubcorporation.runa.R

object RunaColors {
    val BgBase = Color(0xFF0F0F11)
    val BgSurface = Color(0xB816161A)
    val BgSurfaceSolid = Color(0xFF161619)
    val BgSurface2 = Color(0xC7202026)
    val BgSurfaceHover = Color(0xD12A2A32)
    val BgDialog = Color(0xFF151518)
    val ToastBg = Color(0xFF1D1D22)
    val GlassBorder = Color(0x14FFFFFF)
    val GlassHighlight = Color(0x17FFFFFF)
    val LineSoft = Color(0x1CF9D185)
    val LineStrong = Color(0x47DDA35A)

    val TextMain = Color(0xFFEAE6DF)
    val TextSoft = Color(0xFFB4AEA4)
    val Muted = Color(0xFF7C776E)

    val Accent = Color(0xFFDDA35A)
    val AccentSoft = Color(0x21DDA35A)
    val AccentBorder = Color(0x57DDA35A)
    val FocusGold = Color(0xFFF9D185)

    val PowerOn = Color(0xFF58B478)
    val PowerOnSoft = Color(0x2158B478)
    val PowerOnBorder = Color(0x5758B478)
    val PowerOnGlow = Color(0x2B58B478)

    val PowerOff = Color(0xFFD95F52)
    val PowerOffSoft = Color(0x24D95F52)
    val PowerOffBorder = Color(0x5CD95F52)
    val PowerOffGlow = Color(0x30D95F52)

    val PowerPossible = Color(0xFFDDA35A)
    val PowerPossibleSoft = Color(0x24DDA35A)
    val PowerPossibleBorder = Color(0x5CDDA35A)
    val PowerPossibleGlow = Color(0x26DDA35A)

    val PowerUnknown = Color(0xFF5E5B55)
    val PowerUnknownSoft = Color(0x0FEAE6DF)

    val TimelineTrackBg = Color(0xFF202026)
    val SwitchTrackBg = Color(0xFF35353C)
}

val ManropeFontFamily = FontFamily(
    Font(R.font.manrope, FontWeight.Normal),
    Font(R.font.manrope, FontWeight.Medium),
    Font(R.font.manrope, FontWeight.SemiBold),
    Font(R.font.manrope, FontWeight.Bold),
    Font(R.font.manrope, FontWeight.ExtraBold)
)

private val RunaDarkColorScheme = darkColorScheme(
    primary = RunaColors.Accent,
    onPrimary = RunaColors.BgBase,
    primaryContainer = RunaColors.AccentSoft,
    onPrimaryContainer = RunaColors.Accent,
    secondary = RunaColors.PowerOn,
    onSecondary = RunaColors.BgBase,
    background = RunaColors.BgBase,
    onBackground = RunaColors.TextMain,
    surface = RunaColors.BgSurfaceSolid,
    onSurface = RunaColors.TextMain,
    surfaceVariant = RunaColors.ToastBg,
    onSurfaceVariant = RunaColors.TextSoft,
    outline = RunaColors.GlassBorder,
    outlineVariant = RunaColors.LineSoft,
    error = RunaColors.PowerOff,
    onError = RunaColors.BgBase
)

val RunaTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = ManropeFontFamily,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 48.sp,
        lineHeight = 52.sp,
        letterSpacing = (-1.6).sp
    ),
    headlineSmall = TextStyle(
        fontFamily = ManropeFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 27.sp,
        letterSpacing = (-0.5).sp
    ),
    titleMedium = TextStyle(
        fontFamily = ManropeFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 17.sp,
        lineHeight = 22.sp,
        letterSpacing = (-0.3).sp
    ),
    titleSmall = TextStyle(
        fontFamily = ManropeFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = ManropeFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 19.sp
    ),
    bodySmall = TextStyle(
        fontFamily = ManropeFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelMedium = TextStyle(
        fontFamily = ManropeFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 11.sp,
        lineHeight = 14.sp
    ),
    labelSmall = TextStyle(
        fontFamily = ManropeFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 10.sp,
        lineHeight = 13.sp,
        letterSpacing = 1.1.sp
    )
)

@Composable
fun RunaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = RunaDarkColorScheme,
        typography = RunaTypography,
        content = content
    )
}
