package com.nascraft.neerflow.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nascraft.neerflow.R
import com.nascraft.neerflow.data.model.AppLanguage
import com.nascraft.neerflow.data.model.Category
import com.nascraft.neerflow.data.model.CategoryArtType
import com.nascraft.neerflow.ui.theme.NeerColors

fun accentForCategory(artType: CategoryArtType): Color = when (artType) {
    CategoryArtType.WATER_CANS -> NeerColors.RoyalCobalt
    CategoryArtType.RICE -> NeerColors.SkyCornflower
    CategoryArtType.DAL -> NeerColors.DeepCobalt
    CategoryArtType.OTHERS -> NeerColors.RoyalCobalt
}

/**
 * Zepto-style breathable minimal category row with real product thumbnails and spring selection motion.
 */
@Composable
fun CategoryFilterStrip(
    categories: List<Category>,
    selectedCategoryId: String?,
    language: AppLanguage,
    onSelectCategory: (String?) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 2.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.Top
    ) {
        item(key = "all") {
            val selected = selectedCategoryId == null
            val scale by animateFloatAsState(
                targetValue = if (selected) 1.06f else 1f,
                animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium),
                label = "cat_scale_all"
            )
            val tileColor by animateColorAsState(
                targetValue = if (selected) NeerColors.RoyalCobalt else NeerColors.SurfaceWhite,
                label = "cat_all_tile"
            )
            val interactionSource = remember { MutableInteractionSource() }

            Column(
                modifier = Modifier
                    .width(64.dp)
                    .graphicsLayer { scaleX = scale; scaleY = scale }
                    .clickable(interactionSource = interactionSource, indication = null) {
                        onSelectCategory(null)
                    },
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    modifier = Modifier.size(58.dp),
                    shape = RoundedCornerShape(18.dp),
                    color = tileColor,
                    border = BorderStroke(
                        width = if (selected) 2.dp else 1.dp,
                        color = if (selected) NeerColors.LemonVolt else NeerColors.CardStroke
                    ),
                    shadowElevation = if (selected) 6.dp else 0.dp
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.GridView,
                            contentDescription = null,
                            tint = if (selected) Color.White else NeerColors.DeepCobalt,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.filter_all),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = if (selected) NeerColors.DeepCobalt else NeerColors.TextSecondary,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (selected) {
                    Spacer(modifier = Modifier.height(3.dp))
                    Box(
                        modifier = Modifier
                            .size(width = 18.dp, height = 3.dp)
                            .background(NeerColors.DeepCobalt, CircleShape)
                    )
                }
            }
        }

        items(categories, key = { it.id }) { category ->
            val selected = category.id == selectedCategoryId
            val scale by animateFloatAsState(
                targetValue = if (selected) 1.06f else 1f,
                animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium),
                label = "cat_scale_${category.id}"
            )
            val borderColor by animateColorAsState(
                targetValue = if (selected) NeerColors.RoyalCobalt else NeerColors.CardStroke,
                label = "cat_border_${category.id}"
            )
            val interactionSource = remember { MutableInteractionSource() }

            Column(
                modifier = Modifier
                    .width(68.dp)
                    .graphicsLayer { scaleX = scale; scaleY = scale }
                    .clickable(interactionSource = interactionSource, indication = null) {
                        onSelectCategory(category.id)
                    },
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    modifier = Modifier.size(58.dp),
                    shape = RoundedCornerShape(18.dp),
                    color = Color(0xFFF0F4FC),
                    border = BorderStroke(if (selected) 2.5.dp else 1.dp, borderColor),
                    shadowElevation = if (selected) 6.dp else 0.dp
                ) {
                    OriginalCategoryArt(
                        artType = category.artType,
                        size = 58.dp,
                        cornerRadius = 18.dp
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = category.name.resolve(language),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = if (selected) NeerColors.DeepCobalt else NeerColors.TextSecondary,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (selected) {
                    Spacer(modifier = Modifier.height(3.dp))
                    Box(
                        modifier = Modifier
                            .size(width = 18.dp, height = 3.dp)
                            .background(NeerColors.DeepCobalt, CircleShape)
                    )
                }
            }
        }
    }
}
