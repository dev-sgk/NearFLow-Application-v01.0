package com.nascraft.neerflow.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

object NeerDimens {
    val CardRadius = 22.dp
    val CardRadiusSmall = 16.dp
    val CardRadiusLarge = 28.dp
    val PillRadius = 999.dp
    val MinTouchTarget = 48.dp
    val ScreenHorizontalPadding = 16.dp
    val SectionSpacing = 14.dp
}

val NeerShapes = Shapes(
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)
