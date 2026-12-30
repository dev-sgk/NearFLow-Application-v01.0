package com.nascraft.nerzo.ui.customer

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Autorenew
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.LocalDrink
import androidx.compose.material.icons.outlined.LocalShipping
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nascraft.nerzo.R
import com.nascraft.nerzo.data.model.AppLanguage
import com.nascraft.nerzo.data.model.CategoryArtType
import com.nascraft.nerzo.data.model.Product
import com.nascraft.nerzo.data.repository.ShopSnapshot
import com.nascraft.nerzo.ui.components.CategoryFilterStrip
import com.nascraft.nerzo.ui.components.LanguageTogglePill
import com.nascraft.nerzo.ui.components.OrderProgressStepper
import com.nascraft.nerzo.ui.components.OrderStatusChip
import com.nascraft.nerzo.ui.components.PrimaryPillButton
import com.nascraft.nerzo.ui.components.ProductPhotoArt
import com.nascraft.nerzo.ui.components.SolidSurfaceCard
import com.nascraft.nerzo.ui.components.StatusChip
import com.nascraft.nerzo.ui.components.formatInr
import com.nascraft.nerzo.ui.theme.NeerColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private data class HeroSlide(
    val tagRes: Int,
    val titleRes: Int,
    val ctaRes: Int,
    val imageRes: Int,
    val gradient: Brush,
    val targetCategoryId: String?
)

@Composable
fun CustomerHomeFoundation(
    snapshot: ShopSnapshot,
    searchQuery: String,
    selectedCategoryId: String?,
    onSelectCategory: (String?) -> Unit,
    cartQuantities: Map<String, Int>,
    onIncrementProduct: (Product) -> Unit,
    onDecrementProduct: (Product) -> Unit,
    onCreateWeeklyPass: (Product) -> Unit,
    onTogglePassPause: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val lang = snapshot.language
    val customer = snapshot.customers.first { it.id == snapshot.activeCustomerId }
    val scope = rememberCoroutineScope()

    val nextOrder = snapshot.orders.firstOrNull { it.customerId == customer.id }
    val recurringPlan = snapshot.recurringPlans.firstOrNull { it.customerId == customer.id }
    val defaultCanProduct = snapshot.products.firstOrNull { it.id == "prod_20l_can" }
        ?: snapshot.products.firstOrNull()

    val filteredProducts = remember(snapshot.products, selectedCategoryId, searchQuery, lang) {
        snapshot.products.filter { product ->
            val matchesCategory = selectedCategoryId == null || product.categoryId == selectedCategoryId
            val q = searchQuery.trim()
            val matchesSearch = q.isEmpty() ||
                product.name.en.contains(q, ignoreCase = true) ||
                product.name.ta.contains(q, ignoreCase = true)
            matchesCategory && matchesSearch
        }
    }

    val categoryMap = remember(snapshot.categories) {
        snapshot.categories.associateBy { it.id }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow)),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        // 1. Energetic Zepto-style Hero Carousel with floating 3D product pedestal
        if (searchQuery.isBlank()) {
            ZeptoHeroCarousel(
                onActionClick = { slideIndex, targetCatId ->
                    when (slideIndex) {
                        1 -> {
                            if (recurringPlan == null && defaultCanProduct != null) {
                                onCreateWeeklyPass(defaultCanProduct)
                            } else if (recurringPlan != null) {
                                onTogglePassPause(recurringPlan.id)
                            }
                        }
                        else -> {
                            onSelectCategory(targetCatId)
                            if (slideIndex == 0 && defaultCanProduct != null) {
                                onIncrementProduct(defaultCanProduct)
                            }
                        }
                    }
                }
            )
        }

        // 2. Zepto-style category thumbnails
        CategoryFilterStrip(
            categories = snapshot.categories,
            selectedCategoryId = selectedCategoryId,
            language = lang,
            onSelectCategory = onSelectCategory
        )

        // 3. Zepto Quick-Pick Energy Strip (instant 1-tap joy)
        if (searchQuery.isBlank()) {
            QuickPicksEnergyRow(
                hasActivePass = recurringPlan != null,
                onFlashAddCan = {
                    defaultCanProduct?.let { onIncrementProduct(it) }
                },
                onQuickWeeklyPass = {
                    if (recurringPlan == null && defaultCanProduct != null) {
                        onCreateWeeklyPass(defaultCanProduct)
                    } else if (recurringPlan != null) {
                        onTogglePassPause(recurringPlan.id)
                    }
                },
                onFilterStaples = {
                    onSelectCategory(if (selectedCategoryId == "cat_rice") null else "cat_rice")
                }
            )
        }

        // 4. Animated 2-column Zepto-style product storefront grid (right above the fold!)
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = stringResource(R.string.section_catalogue_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = NeerColors.TextPrimary
                    )
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = NeerColors.LemonVolt
                    ) {
                        Text(
                            text = stringResource(R.string.shop_products_count, filteredProducts.size),
                            style = MaterialTheme.typography.labelSmall,
                            color = NeerColors.DeepCobalt,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            AnimatedContent(
                targetState = Pair(selectedCategoryId, searchQuery.trim()),
                transitionSpec = {
                    (fadeIn(tween(240)) + scaleIn(initialScale = 0.96f, animationSpec = tween(240))) togetherWith
                        fadeOut(tween(150))
                },
                label = "product_grid_filter"
            ) { (animatedCategoryId, animatedQuery) ->
                val animatedProducts = remember(snapshot.products, animatedCategoryId, animatedQuery) {
                    snapshot.products.filter { product ->
                        val matchesCategory = animatedCategoryId == null || product.categoryId == animatedCategoryId
                        val matchesSearch = animatedQuery.isEmpty() ||
                            product.name.en.contains(animatedQuery, ignoreCase = true) ||
                            product.name.ta.contains(animatedQuery, ignoreCase = true)
                        matchesCategory && matchesSearch
                    }
                }
                if (animatedProducts.isEmpty()) {
                    SolidSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = stringResource(R.string.no_search_results, animatedQuery),
                            style = MaterialTheme.typography.bodyMedium,
                            color = NeerColors.TextSecondary
                        )
                    }
                } else {
                    val rows = animatedProducts.chunked(2)
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        rows.forEach { rowProducts ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                rowProducts.forEach { product ->
                                    val artType = categoryMap[product.categoryId]?.artType ?: CategoryArtType.OTHERS
                                    val qty = cartQuantities[product.id] ?: 0
                                    MinimalProductCard(
                                        product = product,
                                        artType = artType,
                                        language = lang,
                                        quantityInCart = qty,
                                        onAdd = { onIncrementProduct(product) },
                                        onRemove = { onDecrementProduct(product) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                if (rowProducts.size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        }

        // 5. Modern Deep-Cobalt Bento Metric Card with Volt highlights
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            color = Color.Transparent,
            shadowElevation = 6.dp
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(NeerColors.HeroHeaderGradient)
                    .padding(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0x1EFFFFFF),
                        border = BorderStroke(1.dp, Color(0x30FFFFFF))
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = stringResource(R.string.cans_count_unit, customer.cansThisMonth),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = NeerColors.LemonVolt,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = stringResource(R.string.stat_cans),
                                style = MaterialTheme.typography.labelMedium,
                                color = Color(0xFFDBE4FA),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0x1EFFFFFF),
                        border = BorderStroke(1.dp, Color(0x30FFFFFF))
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = formatInr(customer.outstandingBalanceInr),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = stringResource(R.string.stat_due),
                                style = MaterialTheme.typography.labelMedium,
                                color = Color(0xFFDBE4FA),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0x1EFFFFFF),
                        border = BorderStroke(1.dp, Color(0x30FFFFFF))
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "${customer.emptyCansHeld}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = NeerColors.LemonVolt,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = stringResource(R.string.stat_empty),
                                style = MaterialTheme.typography.labelMedium,
                                color = Color(0xFFDBE4FA),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // 5. Breathing Weekly Water Pass banner
        val passPulse by rememberInfiniteTransition(label = "pass_rings").animateFloat(
            initialValue = 0.94f,
            targetValue = 1.06f,
            animationSpec = infiniteRepeatable(tween(2200), RepeatMode.Reverse),
            label = "pass_wave"
        )
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .animateContentSize(spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow)),
            shape = RoundedCornerShape(18.dp),
            color = Color.Transparent
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(NeerColors.DigitalPassGradient)
            ) {
                Canvas(modifier = Modifier.matchParentSize()) {
                    drawCircle(
                        color = Color(0x1EFFFFFF),
                        radius = size.height * 0.85f * passPulse,
                        center = Offset(size.width * 0.90f, size.height * 0.2f),
                        style = Stroke(width = 2.dp.toPx())
                    )
                    drawCircle(
                        color = Color(0x14E3EF4F),
                        radius = size.height * 0.55f * passPulse,
                        center = Offset(size.width * 0.90f, size.height * 0.2f),
                        style = Stroke(width = 2.dp.toPx())
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(Color(0x24FFFFFF)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Autorenew,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.weekly_plan_banner_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                                StatusChip(
                                    label = stringResource(
                                        when {
                                            recurringPlan == null -> R.string.setup_pass_badge
                                            recurringPlan.isPaused -> R.string.paused_pass_badge
                                            else -> R.string.active_pass_badge
                                        }
                                    ),
                                    containerColor = NeerColors.LemonVolt,
                                    contentColor = NeerColors.DeepCobalt
                                )
                            }
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = recurringPlan?.scheduleLabel?.resolve(lang)
                                    ?: stringResource(R.string.weekly_plan_banner_subtitle),
                                style = MaterialTheme.typography.bodyMedium,
                                color = NeerColors.TextOnBlueMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(10.dp))

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = NeerColors.LemonVolt,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                scope.launch {
                                    if (recurringPlan != null) {
                                        onTogglePassPause(recurringPlan.id)
                                    } else if (defaultCanProduct != null) {
                                        onCreateWeeklyPass(defaultCanProduct)
                                    }
                                }
                            }
                    ) {
                        Text(
                            text = when {
                                recurringPlan == null -> stringResource(R.string.setup_pass_cta)
                                recurringPlan.isPaused -> stringResource(R.string.resume_label)
                                else -> stringResource(R.string.pause_label)
                            },
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = NeerColors.DeepCobalt,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        }

        // 6. Active Order Tracker (shown when an order is placed)
        AnimatedVisibility(
            visible = nextOrder != null,
            enter = expandVertically(spring(dampingRatio = 0.8f)) + fadeIn(tween(260)),
            exit = shrinkVertically() + fadeOut()
        ) {
            if (nextOrder != null) {
                SolidSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(NeerColors.ActionBlueSoft),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.LocalShipping,
                                    contentDescription = null,
                                    tint = NeerColors.RoyalCobalt,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "${stringResource(R.string.next_delivery_title)} • ${nextOrder.orderNumber}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = NeerColors.TextPrimary
                                )
                                Text(
                                    text = "${nextOrder.slotLabel.resolve(lang)} • ${formatInr(nextOrder.totalInr)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = NeerColors.TextSecondary
                                )
                            }
                        }
                        OrderStatusChip(status = nextOrder.status)
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    OrderProgressStepper(status = nextOrder.status)

                    if (!nextOrder.assignedToName.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = stringResource(R.string.driver_label, nextOrder.assignedToName),
                            style = MaterialTheme.typography.labelMedium,
                            color = NeerColors.TextSecondary
                        )
                    }
                }
            }
        }

        // 7. Reassuring Promise Ribbon
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            PromiseBadge(
                icon = Icons.Outlined.LocalShipping,
                label = stringResource(R.string.promise_1),
                modifier = Modifier.weight(1f)
            )
            PromiseBadge(
                icon = Icons.Outlined.Inventory2,
                label = stringResource(R.string.promise_2),
                modifier = Modifier.weight(1f)
            )
            PromiseBadge(
                icon = Icons.Outlined.Payments,
                label = stringResource(R.string.promise_3),
                modifier = Modifier.weight(1f)
            )
        }

        // 8. Zepto / Swiggy style Warm Editorial Brand Footer
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color.White,
                shadowElevation = 2.dp,
                border = BorderStroke(1.dp, NeerColors.CardStroke)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.logo_nerzo),
                    contentDescription = stringResource(R.string.app_name),
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .size(72.dp)
                        .padding(4.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.footer_headline),
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontSize = 26.sp,
                        lineHeight = 32.sp
                    ),
                    fontWeight = FontWeight.Bold,
                    color = NeerColors.SkyCornflower.copy(alpha = 0.65f)
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.footer_subline),
                    style = MaterialTheme.typography.labelMedium,
                    color = NeerColors.TextTertiary
                )
            }
        }
    }
}

@Composable
private fun ZeptoHeroCarousel(
    onActionClick: (slideIndex: Int, targetCategoryId: String?) -> Unit
) {
    val slides = remember {
        listOf(
            HeroSlide(
                tagRes = R.string.hero_1_tag,
                titleRes = R.string.hero_1_title,
                ctaRes = R.string.hero_1_cta,
                imageRes = R.drawable.img_water_can_20l,
                gradient = Brush.linearGradient(listOf(NeerColors.DeepCobalt, NeerColors.RoyalCobalt)),
                targetCategoryId = "cat_cans"
            ),
            HeroSlide(
                tagRes = R.string.hero_2_tag,
                titleRes = R.string.hero_2_title,
                ctaRes = R.string.hero_2_cta,
                imageRes = R.drawable.img_water_can_10l,
                gradient = Brush.linearGradient(listOf(NeerColors.RoyalCobalt, NeerColors.SkyCornflower)),
                targetCategoryId = "cat_cans"
            ),
            HeroSlide(
                tagRes = R.string.hero_3_tag,
                titleRes = R.string.hero_3_title,
                ctaRes = R.string.hero_3_cta,
                imageRes = R.drawable.img_rice_bag,
                gradient = Brush.linearGradient(listOf(NeerColors.DeepCobalt, NeerColors.SkyCornflower)),
                targetCategoryId = null
            )
        )
    }

    val floatBob by rememberInfiniteTransition(label = "hero_float").animateFloat(
        initialValue = -4f,
        targetValue = 4f,
        animationSpec = infiniteRepeatable(tween(2000), RepeatMode.Reverse),
        label = "hero_bob_y"
    )

    val pagerState = rememberPagerState(pageCount = { slides.size })
    LaunchedEffect(pagerState.settledPage) {
        delay(4200)
        val next = (pagerState.currentPage + 1) % slides.size
        pagerState.animateScrollToPage(next)
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        HorizontalPager(
            state = pagerState,
            pageSpacing = 12.dp,
            modifier = Modifier.fillMaxWidth()
        ) { page ->
            val slide = slides[page]
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                color = Color.Transparent,
                shadowElevation = 6.dp
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(slide.gradient)
                ) {
                    Canvas(modifier = Modifier.matchParentSize()) {
                        drawCircle(
                            color = Color(0x1EE3EF4F),
                            radius = size.height * 0.72f,
                            center = Offset(size.width * 0.84f, size.height * 0.50f)
                        )
                        drawCircle(
                            color = Color(0x16FFFFFF),
                            radius = size.height * 0.50f,
                            center = Offset(size.width * 0.84f, size.height * 0.50f),
                            style = Stroke(width = 2.dp.toPx())
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = NeerColors.LemonVolt
                            ) {
                                Text(
                                    text = stringResource(slide.tagRes),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = NeerColors.DeepCobalt,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = stringResource(slide.titleRes),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                lineHeight = 25.sp
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = NeerColors.LemonVolt,
                                shadowElevation = 2.dp,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onActionClick(page, slide.targetCategoryId) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Text(
                                        text = stringResource(slide.ctaRes),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = NeerColors.DeepCobalt
                                    )
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
                                        contentDescription = null,
                                        tint = NeerColors.DeepCobalt,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.width(10.dp))

                        Surface(
                            modifier = Modifier
                                .size(98.dp)
                                .offset(y = floatBob.dp),
                            shape = CircleShape,
                            color = Color(0xFFF5F7FC),
                            border = BorderStroke(2.dp, NeerColors.LemonVolt.copy(alpha = 0.7f)),
                            shadowElevation = 6.dp
                        ) {
                            Image(
                                painter = painterResource(id = slide.imageRes),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(8.dp)
                                    .clip(CircleShape)
                            )
                        }
                    }
                }
            }
        }

        // Animated page indicator pills
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            repeat(slides.size) { index ->
                val active = pagerState.currentPage == index
                val width by animateDpAsState(
                    targetValue = if (active) 20.dp else 6.dp,
                    animationSpec = spring(stiffness = Spring.StiffnessMedium),
                    label = "dot_w_$index"
                )
                Box(
                    modifier = Modifier
                        .padding(horizontal = 3.dp)
                        .height(6.dp)
                        .width(width)
                        .clip(CircleShape)
                        .background(if (active) NeerColors.RoyalCobalt else NeerColors.CardStroke)
                )
            }
        }
    }
}

@Composable
private fun PromiseBadge(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier
) {
    SolidSurfaceCard(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 12.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(NeerColors.ActionBlueSoft),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = NeerColors.RoyalCobalt,
                    modifier = Modifier.size(17.dp)
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = NeerColors.TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun MinimalStatColumn(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        AnimatedContent(
            targetState = value,
            transitionSpec = {
                (slideInVertically { -it / 2 } + fadeIn()) togetherWith
                    (slideOutVertically { it / 2 } + fadeOut())
            },
            label = "stat_roll_$label"
        ) { current ->
            Text(
                text = current,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = valueColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = NeerColors.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun QuickPicksEnergyRow(
    hasActivePass: Boolean,
    onFlashAddCan: () -> Unit,
    onQuickWeeklyPass: () -> Unit,
    onFilterStaples: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        QuickEnergyPill(
            icon = Icons.Outlined.LocalDrink,
            label = stringResource(R.string.quick_flash_can),
            containerColor = NeerColors.DeepCobalt,
            contentColor = Color.White,
            badgeColor = NeerColors.LemonVolt,
            onClick = onFlashAddCan
        )
        QuickEnergyPill(
            icon = Icons.Outlined.Autorenew,
            label = stringResource(R.string.quick_weekly_pass),
            containerColor = if (hasActivePass) NeerColors.LemonVolt else NeerColors.ActionBlueSoft,
            contentColor = NeerColors.DeepCobalt,
            badgeColor = if (hasActivePass) NeerColors.DeepCobalt else NeerColors.RoyalCobalt,
            onClick = onQuickWeeklyPass
        )
        QuickEnergyPill(
            icon = Icons.Outlined.Restaurant,
            label = stringResource(R.string.quick_kitchen_combo),
            containerColor = NeerColors.SurfaceWhite,
            contentColor = NeerColors.DeepCobalt,
            badgeColor = NeerColors.SkyCornflower,
            border = BorderStroke(1.dp, NeerColors.CardStroke),
            onClick = onFilterStaples
        )
    }
}

@Composable
private fun QuickEnergyPill(
    icon: ImageVector,
    label: String,
    containerColor: Color,
    contentColor: Color,
    badgeColor: Color,
    border: BorderStroke? = null,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        border = border,
        shadowElevation = 2.dp,
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(badgeColor.copy(alpha = 0.22f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (containerColor == NeerColors.DeepCobalt) NeerColors.LemonVolt else contentColor,
                    modifier = Modifier.size(14.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = contentColor,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun MinimalProductCard(
    product: Product,
    artType: CategoryArtType,
    language: AppLanguage,
    quantityInCart: Int,
    onAdd: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier
) {
    val addInteraction = remember { MutableInteractionSource() }
    val addPressed by addInteraction.collectIsPressedAsState()
    val addScale by animateFloatAsState(
        targetValue = if (addPressed) 0.92f else 1f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium),
        label = "add_bounce_${product.id}"
    )

    val badgeRes = when (product.id) {
        "prod_20l_can" -> R.string.badge_bestseller
        "prod_10l_can" -> R.string.badge_chilled_ro
        "prod_ponni_rice" -> R.string.badge_value_pack
        else -> R.string.badge_fresh_pure
    }

    SolidSurfaceCard(
        modifier = modifier,
        border = BorderStroke(
            width = if (quantityInCart > 0) 1.5.dp else 1.dp,
            color = if (quantityInCart > 0) NeerColors.RoyalCobalt else NeerColors.CardStroke
        ),
        contentPadding = PaddingValues(10.dp)
    ) {
        // Zepto-style studio photo stage with top corner badge & bottom-right overlapping ADD CTA
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(126.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(116.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        Brush.verticalGradient(
                            listOf(Color(0xFFF0F4FC), Color(0xFFE6EEFD))
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                ProductPhotoArt(
                    productId = product.id,
                    fallbackCategory = artType,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(6.dp)
                )
            }

            // Energetic top-left product badge
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = NeerColors.LemonVolt,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
            ) {
                Text(
                    text = stringResource(badgeRes),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                    fontWeight = FontWeight.Bold,
                    color = NeerColors.DeepCobalt,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }

            // Overlapping Zepto-style ADD / Stepper button docked bottom-right
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 4.dp)
            ) {
                AnimatedContent(
                    targetState = quantityInCart > 0,
                    transitionSpec = {
                        (fadeIn(tween(180)) + scaleIn(initialScale = 0.9f)) togetherWith fadeOut(tween(140))
                    },
                    label = "cart_stepper_${product.id}"
                ) { hasItems ->
                    if (!hasItems) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = NeerColors.SurfaceWhite,
                            border = BorderStroke(1.5.dp, NeerColors.RoyalCobalt),
                            shadowElevation = 3.dp,
                            modifier = Modifier
                                .graphicsLayer { scaleX = addScale; scaleY = addScale }
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(interactionSource = addInteraction, indication = null, onClick = onAdd)
                        ) {
                            Text(
                                text = stringResource(R.string.add_button),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = NeerColors.DeepCobalt,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                            )
                        }
                    } else {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = NeerColors.DeepCobalt,
                            shadowElevation = 3.dp
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Remove,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable(onClick = onRemove)
                                        .padding(2.dp)
                                )
                                AnimatedContent(
                                    targetState = quantityInCart,
                                    transitionSpec = {
                                        (slideInVertically { -it } + fadeIn()) togetherWith
                                            (slideOutVertically { it } + fadeOut())
                                    },
                                    label = "qty_roll_${product.id}"
                                ) { count ->
                                    Text(
                                        text = "$count",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = NeerColors.LemonVolt,
                                        modifier = Modifier.padding(horizontal = 6.dp)
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Outlined.Add,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable(onClick = onAdd)
                                        .padding(2.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Fast 15-min delivery tag + unit pill
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(5.dp),
                color = NeerColors.ActionBlueSoft
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Bolt,
                        contentDescription = null,
                        tint = NeerColors.RoyalCobalt,
                        modifier = Modifier.size(11.dp)
                    )
                    Text(
                        text = stringResource(R.string.eta_15_mins),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        fontWeight = FontWeight.Bold,
                        color = NeerColors.RoyalCobalt
                    )
                }
            }
            Text(
                text = product.unit.resolve(language),
                style = MaterialTheme.typography.labelSmall,
                color = NeerColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.height(5.dp))

        Text(
            text = product.name.resolve(language),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = NeerColors.TextPrimary,
            minLines = 2,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = formatInr(product.priceInr),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = NeerColors.DeepCobalt
        )
    }
}
