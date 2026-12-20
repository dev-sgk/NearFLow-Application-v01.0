package com.nascraft.neerflow.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nascraft.neerflow.R
import com.nascraft.neerflow.data.model.CategoryArtType

fun drawableForCategory(artType: CategoryArtType): Int = when (artType) {
    CategoryArtType.WATER_CANS -> R.drawable.img_water_can_20l
    CategoryArtType.RICE -> R.drawable.img_rice_bag
    CategoryArtType.DAL -> R.drawable.img_dal_jar
    CategoryArtType.OTHERS -> R.drawable.img_oil_bottle
}

fun drawableForProduct(productId: String, fallbackCategory: CategoryArtType): Int = when (productId) {
    "prod_20l_can" -> R.drawable.img_water_can_20l
    "prod_10l_can" -> R.drawable.img_water_can_10l
    "prod_ponni_rice" -> R.drawable.img_rice_bag
    "prod_toor_dal" -> R.drawable.img_dal_jar
    "prod_gingelly_oil" -> R.drawable.img_oil_bottle
    else -> drawableForCategory(fallbackCategory)
}

@Composable
fun OriginalCategoryArt(
    artType: CategoryArtType,
    modifier: Modifier = Modifier,
    size: Dp = 56.dp,
    cornerRadius: Dp = 16.dp
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background(Color(0xFFF0F4FC)),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(id = drawableForCategory(artType)),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
fun ProductPhotoArt(
    productId: String,
    fallbackCategory: CategoryArtType,
    modifier: Modifier = Modifier
) {
    Image(
        painter = painterResource(id = drawableForProduct(productId, fallbackCategory)),
        contentDescription = null,
        contentScale = ContentScale.Fit,
        modifier = modifier
    )
}
