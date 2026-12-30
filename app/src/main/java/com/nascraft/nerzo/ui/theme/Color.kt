package com.nascraft.nerzo.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

object NeerColors {
    // Exact 4-color palette from user swatch
    val DeepCobalt = Color(0xFF1F06AC)     // #1F06AC
    val RoyalCobalt = Color(0xFF0F42C0)    // #0F42C0
    val SkyCornflower = Color(0xFF5882E8)  // #5882E8
    val LemonVolt = Color(0xFFE3EF4F)      // #E3EF4F

    // Mapped aliases strictly using the 4-color palette + clean white/neutral
    val MidnightSlate = DeepCobalt
    val MidnightViolet = DeepCobalt
    val VividIndigo = RoyalCobalt
    val ElectricPurple = RoyalCobalt
    val AzureBlue = SkyCornflower
    val NeonVolt = LemonVolt

    val DeepSky = DeepCobalt
    val SkyGradientTop = RoyalCobalt
    val SkyGradientMid = SkyCornflower
    val CanvasBackground = Color(0xFFF2F5FC)
    val DeepNight = Color(0xFF12036B)

    val ActionBlue = RoyalCobalt
    val ActionBlueBright = SkyCornflower
    val ActionBlueSoft = Color(0xFFEAF0FE) // Light tint of #5882E8

    val AccentRed = DeepCobalt
    val AccentRedSoft = Color(0xFFEBF0FD)

    val Emerald = RoyalCobalt
    val EmeraldSoft = Color(0xFFEBF0FD)

    val TealWater = SkyCornflower
    val TealSoft = Color(0xFFEBF0FD)

    val AmberGold = LemonVolt
    val AmberText = DeepCobalt
    val AmberSoft = LemonVolt

    val Violet = RoyalCobalt
    val VioletSoft = Color(0xFFEBF0FD)

    // Neutral crisp white & light surfaces
    val SurfaceWhite = Color(0xFFFFFFFF)
    val CardStroke = Color(0xFFDDE3F2)
    val FrostedWhite = Color(0x2EFFFFFF)
    val FrostedWhiteStrong = Color(0xEBFFFFFF)
    val FrostedBorderTop = Color(0xB3FFFFFF)
    val FrostedBorderBottom = Color(0x33FFFFFF)

    val TextPrimary = Color(0xFF131836)
    val TextSecondary = Color(0xFF4E5878)
    val TextTertiary = Color(0xFF8C96B2)
    val TextOnBlue = Color(0xFFFFFFFF)
    val TextOnBlueMuted = Color(0xFFDBE4FA)

    val SuccessGreen = DeepCobalt
    val SuccessGreenSoft = LemonVolt
    val WarningAmber = DeepCobalt
    val WarningAmberSoft = Color(0xFFF5F8B8)
    val NeutralSlate = Color(0xFF64748B)
    val NeutralSlateSoft = Color(0xFFF0F4FC)

    val HeroHeaderGradient: Brush = Brush.linearGradient(
        colors = listOf(Color(0xFF12036B), DeepCobalt, RoyalCobalt)
    )

    val ActionButtonGradient: Brush = Brush.horizontalGradient(
        colors = listOf(DeepCobalt, RoyalCobalt)
    )

    val DigitalPassGradient: Brush = Brush.linearGradient(
        colors = listOf(Color(0xFF12036B), DeepCobalt, RoyalCobalt)
    )

    val GlassBorderGradient: Brush = Brush.verticalGradient(
        colors = listOf(FrostedBorderTop, FrostedBorderBottom)
    )
}
