package com.jaanify.shared

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Shared native visual tokens. Figma: Jaanify Mobile UI System. */
object JaanifyDesign {
    val primary = Color(0xFFA72A62)
    val deep = Color(0xFF721D48)
    val ink = Color(0xFF201D2A)
    val muted = Color(0xFF615B6B)
    val canvas = Color(0xFFFCF9FB)
    val surface = Color.White
    val stroke = Color(0xFFE7DDE4)
    val success = Color(0xFF157B55)
    val error = Color(0xFFB42345)
    val iris = Color(0xFF65558A)
    val soft = Color(0xFFF8E8EF)
    val call = Color(0xFF35263B)
    val touch = 48.dp
    val buttonHeight = 52.dp
    val fieldRadius = 12.dp
    val cardRadius = 18.dp
    val sheetRadius = 24.dp
    val gutter = 16.dp

    val colors = lightColorScheme(
        primary = primary, onPrimary = surface, primaryContainer = soft, onPrimaryContainer = deep,
        secondary = iris, background = canvas, onBackground = ink, surface = surface, onSurface = ink,
        surfaceVariant = soft, onSurfaceVariant = muted, outline = stroke, error = error, onError = surface
    )
    val shapes = Shapes(
        extraSmall = RoundedCornerShape(8.dp), small = RoundedCornerShape(fieldRadius),
        medium = RoundedCornerShape(cardRadius), large = RoundedCornerShape(sheetRadius),
        extraLarge = RoundedCornerShape(28.dp)
    )
    // Platform system font supports accessibility font scaling on Android and iOS.
    val typography = Typography(
        headlineLarge = TextStyle(fontSize = 32.sp, lineHeight = 40.sp, fontWeight = FontWeight.Bold),
        headlineMedium = TextStyle(fontSize = 25.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold),
        titleLarge = TextStyle(fontSize = 25.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold),
        titleMedium = TextStyle(fontSize = 17.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold),
        bodyLarge = TextStyle(fontSize = 15.sp, lineHeight = 22.sp),
        bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
        bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp),
        labelLarge = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
        labelMedium = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium)
    )
}
