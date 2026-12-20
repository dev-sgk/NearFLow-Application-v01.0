package com.nascraft.neerflow.ui.customer

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Autorenew
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nascraft.neerflow.R
import com.nascraft.neerflow.data.model.CategoryArtType
import com.nascraft.neerflow.data.model.PaymentMode
import com.nascraft.neerflow.data.model.Product
import com.nascraft.neerflow.data.repository.ShopSnapshot
import com.nascraft.neerflow.ui.components.CategoryFilterStrip
import com.nascraft.neerflow.ui.components.ProductPhotoArt
import com.nascraft.neerflow.ui.components.SolidSurfaceCard
import com.nascraft.neerflow.ui.components.StatusChip
import com.nascraft.neerflow.ui.components.formatInr
import com.nascraft.neerflow.ui.theme.NeerColors

@Composable
fun CustomerShopScreen(
    snapshot: ShopSnapshot,
    selectedCategoryId: String?,
    onSelectCategory: (String?) -> Unit,
    cartQuantities: Map<String, Int>,
    onIncrementProduct: (Product) -> Unit,
    onDecrementProduct: (Product) -> Unit,
    onOpenRecurringTab: () -> Unit,
    modifier: Modifier = Modifier
) {
    val lang = snapshot.language
    var localSearch by remember { mutableStateOf("") }
    val categoryMap = remember(snapshot.categories) { snapshot.categories.associateBy { it.id } }

    val filteredProducts = remember(snapshot.products, selectedCategoryId, localSearch) {
        snapshot.products.filter { product ->
            val matchesCat = selectedCategoryId == null || product.categoryId == selectedCategoryId
            val q = localSearch.trim()
            val matchesSearch = q.isEmpty() ||
                product.name.en.contains(q, ignoreCase = true) ||
                product.name.ta.contains(q, ignoreCase = true)
            matchesCat && matchesSearch
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Title + count
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.section_catalogue_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = NeerColors.TextPrimary
            )
            Text(
                text = stringResource(R.string.shop_products_count, filteredProducts.size),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = NeerColors.RoyalCobalt
            )
        }

        // Search input
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = NeerColors.SurfaceWhite,
            border = BorderStroke(1.dp, NeerColors.CardStroke)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 46.dp)
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Outlined.Search,
                    contentDescription = null,
                    tint = NeerColors.RoyalCobalt,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Box(modifier = Modifier.weight(1f)) {
                    if (localSearch.isEmpty()) {
                        Text(
                            text = stringResource(R.string.search_hint),
                            style = MaterialTheme.typography.bodyMedium,
                            color = NeerColors.TextTertiary
                        )
                    }
                    BasicTextField(
                        value = localSearch,
                        onValueChange = { localSearch = it },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            color = NeerColors.TextPrimary,
                            fontWeight = FontWeight.Medium
                        ),
                        cursorBrush = SolidColor(NeerColors.RoyalCobalt),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (localSearch.isNotEmpty()) {
                    IconButton(onClick = { localSearch = "" }, modifier = Modifier.size(30.dp)) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = stringResource(R.string.clear_search_cd),
                            tint = NeerColors.TextSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        // Category chips
        CategoryFilterStrip(
            categories = snapshot.categories,
            selectedCategoryId = selectedCategoryId,
            language = lang,
            onSelectCategory = onSelectCategory
        )

        // Featured Weekly Plan banner (PRD 5.11)
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .clickable(onClick = onOpenRecurringTab),
            shape = RoundedCornerShape(16.dp),
            color = Color.Transparent
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(NeerColors.HeroHeaderGradient)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Autorenew,
                        contentDescription = null,
                        tint = NeerColors.LemonVolt,
                        modifier = Modifier.size(22.dp)
                    )
                    Column {
                        Text(
                            text = stringResource(R.string.weekly_plan_banner_title),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = stringResource(R.string.weekly_plan_banner_subtitle),
                            style = MaterialTheme.typography.labelMedium,
                            color = NeerColors.TextOnBlueMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                StatusChip(
                    label = stringResource(R.string.setup_pass_cta),
                    containerColor = NeerColors.LemonVolt,
                    contentColor = NeerColors.DeepCobalt
                )
            }
        }

        // Product List
        if (filteredProducts.isEmpty()) {
            SolidSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = stringResource(R.string.no_search_results, localSearch),
                    style = MaterialTheme.typography.bodyMedium,
                    color = NeerColors.TextSecondary
                )
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                filteredProducts.forEach { product ->
                    val artType = categoryMap[product.categoryId]?.artType ?: CategoryArtType.OTHERS
                    val qty = cartQuantities[product.id] ?: 0
                    ShopProductRowCard(
                        product = product,
                        artType = artType,
                        language = lang,
                        quantityInCart = qty,
                        onAdd = { onIncrementProduct(product) },
                        onRemove = { onDecrementProduct(product) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ShopProductRowCard(
    product: Product,
    artType: CategoryArtType,
    language: com.nascraft.neerflow.data.model.AppLanguage,
    quantityInCart: Int,
    onAdd: () -> Unit,
    onRemove: () -> Unit
) {
    SolidSurfaceCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFFF0F4FC)),
                contentAlignment = Alignment.Center
            ) {
                ProductPhotoArt(
                    productId = product.id,
                    fallbackCategory = artType,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(4.dp)
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = product.name.resolve(language),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = NeerColors.TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = product.unit.resolve(language),
                        style = MaterialTheme.typography.labelMedium,
                        color = NeerColors.TextSecondary
                    )
                    Text(
                        text = "•",
                        style = MaterialTheme.typography.labelMedium,
                        color = NeerColors.TextTertiary
                    )
                    Text(
                        text = stringResource(
                            if (product.isAvailable && product.stockCount > 0) {
                                R.string.in_stock_label
                            } else {
                                R.string.out_of_stock_label
                            }
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (product.isAvailable && product.stockCount > 0) {
                            NeerColors.RoyalCobalt
                        } else {
                            NeerColors.TextTertiary
                        },
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = formatInr(product.priceInr),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = NeerColors.DeepCobalt
                )
            }

            AnimatedContent(
                targetState = quantityInCart > 0,
                transitionSpec = { (fadeIn() + scaleIn(initialScale = 0.9f)) togetherWith fadeOut() },
                label = "shop_stepper_${product.id}"
            ) { hasItems ->
                if (!hasItems) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = NeerColors.SurfaceWhite,
                        border = BorderStroke(1.2.dp, NeerColors.RoyalCobalt),
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(enabled = product.isAvailable && product.stockCount > 0, onClick = onAdd)
                    ) {
                        Text(
                            text = stringResource(R.string.add_button),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = NeerColors.RoyalCobalt,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = NeerColors.DeepCobalt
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
                                label = "shop_qty_${product.id}"
                            ) { count ->
                                Text(
                                    text = "$count",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 7.dp)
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
}

/**
 * Zepto-style checkout drawer supporting express ETA banner, live item steppers,
 * 1-tap add-ons, editable delivery address, 3 delivery slots, COD & Month-End Credit,
 * and an itemized non-GST bill summary.
 */
@Composable
fun CheckoutSheetContent(
    snapshot: ShopSnapshot,
    cartQuantities: Map<String, Int>,
    onConfirmOrder: (address: String, paymentMode: PaymentMode, slotEn: String, slotTa: String) -> Unit,
    onIncrementProduct: (Product) -> Unit = {},
    onDecrementProduct: (Product) -> Unit = {}
) {
    val customer = snapshot.customers.first { it.id == snapshot.activeCustomerId }
    val lang = snapshot.language
    var address by remember(customer.address) { mutableStateOf(customer.address) }
    var editingAddress by remember(customer.address) { mutableStateOf(customer.address.isBlank()) }
    var selectedPayment by remember { mutableStateOf(PaymentMode.CASH_ON_DELIVERY) }
    var selectedSlotIndex by remember { mutableStateOf(0) }

    val slots = listOf(
        Triple(R.string.slot_morning, "Morning 7–9 AM", "காலை 7–9 மணி"),
        Triple(R.string.slot_morning_late, "Morning 9–11 AM", "காலை 9–11 மணி"),
        Triple(R.string.slot_evening, "Evening 5–7 PM", "மாலை 5–7 மணி")
    )

    val categoryMap = remember(snapshot.categories) { snapshot.categories.associateBy { it.id } }
    val cartItems = cartQuantities.entries.mapNotNull { (id, qty) ->
        val p = snapshot.products.firstOrNull { it.id == id } ?: return@mapNotNull null
        p to qty
    }
    val addOnSuggestions = remember(snapshot.products, cartQuantities.toMap()) {
        snapshot.products.filter { prod ->
            prod.isAvailable && prod.stockCount > 0 && (cartQuantities[prod.id] ?: 0) == 0
        }.take(5)
    }
    val totalItemCount = cartItems.sumOf { it.second }
    val totalInr = cartItems.sumOf { (p, q) -> p.priceInr * q }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 690.dp)
            .background(NeerColors.CanvasBackground)
    ) {
        // Vibrant Zepto-style Cobalt Header with Express ETA + LemonVolt FREE tag
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(NeerColors.HeroHeaderGradient)
                .padding(horizontal = 20.dp, vertical = 14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .width(38.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.35f))
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(NeerColors.LemonVolt),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Bolt,
                                contentDescription = null,
                                tint = NeerColors.DeepCobalt,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column {
                            Text(
                                text = stringResource(R.string.checkout_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White
                            )
                            Text(
                                text = stringResource(R.string.checkout_eta_banner),
                                style = MaterialTheme.typography.labelMedium,
                                color = NeerColors.TextOnBlueMuted
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = NeerColors.LemonVolt
                    ) {
                        Text(
                            text = stringResource(R.string.free_delivery_tag),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = NeerColors.DeepCobalt,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }

        // Savings Highlight Bar
        Surface(
            color = NeerColors.LemonVolt.copy(alpha = 0.28f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = NeerColors.DeepCobalt,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = stringResource(R.string.savings_banner_text),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = NeerColors.DeepCobalt
                )
            }
        }

        // Scrollable Zepto Card Stack
        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Delivering To Address Card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = NeerColors.SurfaceWhite,
                border = BorderStroke(1.dp, NeerColors.CardStroke),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(NeerColors.ActionBlueSoft),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.LocationOn,
                                    contentDescription = null,
                                    tint = NeerColors.RoyalCobalt,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Text(
                                text = stringResource(R.string.delivering_to_label),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = NeerColors.TextPrimary
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = NeerColors.ActionBlueSoft,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { editingAddress = !editingAddress }
                        ) {
                            Text(
                                text = stringResource(
                                    if (editingAddress) R.string.done_cta else R.string.change_cta
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = NeerColors.RoyalCobalt,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    if (editingAddress) {
                        OutlinedTextField(
                            value = address,
                            onValueChange = { address = it },
                            placeholder = { Text(stringResource(R.string.delivery_address_hint)) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = NeerColors.RoyalCobalt,
                                unfocusedBorderColor = NeerColors.CardStroke
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        Text(
                            text = address.ifBlank { stringResource(R.string.delivery_address_hint) },
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = NeerColors.TextPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (customer.name.isNotBlank()) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = listOf(customer.name, customer.phone)
                                    .filter { it.isNotBlank() }
                                    .joinToString(" • "),
                                style = MaterialTheme.typography.labelSmall,
                                color = NeerColors.TextSecondary
                            )
                        }
                    }
                }
            }

            // 2. Interactive Cart Items Review Card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = NeerColors.SurfaceWhite,
                border = BorderStroke(1.dp, NeerColors.CardStroke),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = stringResource(R.string.cart_review_items_title, totalItemCount),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = NeerColors.TextPrimary
                    )
                    cartItems.forEachIndexed { index, (prod, qty) ->
                        val artType = categoryMap[prod.categoryId]?.artType ?: CategoryArtType.OTHERS
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color(0xFFF0F4FC)),
                                contentAlignment = Alignment.Center
                            ) {
                                ProductPhotoArt(
                                    productId = prod.id,
                                    fallbackCategory = artType,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(4.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = prod.name.resolve(lang),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = NeerColors.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = prod.unit.resolve(lang),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = NeerColors.TextSecondary
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(9.dp),
                                color = NeerColors.DeepCobalt
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 3.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Remove,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier
                                            .size(20.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .clickable { onDecrementProduct(prod) }
                                            .padding(2.dp)
                                    )
                                    AnimatedContent(
                                        targetState = qty,
                                        transitionSpec = {
                                            (slideInVertically { -it } + fadeIn()) togetherWith
                                                (slideOutVertically { it } + fadeOut())
                                        },
                                        label = "checkout_qty_${prod.id}"
                                    ) { count ->
                                        Text(
                                            text = "$count",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                            modifier = Modifier.padding(horizontal = 6.dp)
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.Outlined.Add,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier
                                            .size(20.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .clickable { onIncrementProduct(prod) }
                                            .padding(2.dp)
                                    )
                                }
                            }
                            Text(
                                text = formatInr(prod.priceInr * qty),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = NeerColors.TextPrimary
                            )
                        }
                        if (index < cartItems.lastIndex) {
                            HorizontalDivider(color = NeerColors.CardStroke.copy(alpha = 0.6f))
                        }
                    }
                }
            }

            // 3. Zepto-style 1-Tap Add-ons Strip
            if (addOnSuggestions.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.last_minute_addons_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = NeerColors.TextPrimary
                        )
                        Text(
                            text = stringResource(R.string.last_minute_addons_sub),
                            style = MaterialTheme.typography.labelSmall,
                            color = NeerColors.RoyalCobalt,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(addOnSuggestions, key = { it.id }) { prod ->
                            val artType = categoryMap[prod.categoryId]?.artType ?: CategoryArtType.OTHERS
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = NeerColors.SurfaceWhite,
                                border = BorderStroke(1.dp, NeerColors.CardStroke),
                                modifier = Modifier.width(142.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(Color(0xFFF0F4FC)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        ProductPhotoArt(
                                            productId = prod.id,
                                            fallbackCategory = artType,
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(3.dp)
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = prod.name.resolve(lang),
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = NeerColors.TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = formatInr(prod.priceInr),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = NeerColors.DeepCobalt
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = NeerColors.ActionBlueSoft,
                                            border = BorderStroke(1.dp, NeerColors.RoyalCobalt.copy(alpha = 0.45f)),
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .clickable { onIncrementProduct(prod) }
                                        ) {
                                            Text(
                                                text = "+ ${stringResource(R.string.add_button)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = NeerColors.DeepCobalt,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 4. Delivery Slot Card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = NeerColors.SurfaceWhite,
                border = BorderStroke(1.dp, NeerColors.CardStroke),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Schedule,
                            contentDescription = null,
                            tint = NeerColors.RoyalCobalt,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = stringResource(R.string.delivery_slot_label),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = NeerColors.TextPrimary
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        slots.forEachIndexed { idx, (resId, _, _) ->
                            val selected = idx == selectedSlotIndex
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) NeerColors.ActionBlueSoft else NeerColors.CanvasBackground,
                                border = BorderStroke(
                                    if (selected) 1.5.dp else 1.dp,
                                    if (selected) NeerColors.RoyalCobalt else NeerColors.CardStroke
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { selectedSlotIndex = idx }
                            ) {
                                Text(
                                    text = stringResource(resId),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) NeerColors.DeepCobalt else NeerColors.TextPrimary,
                                    maxLines = 2,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp)
                                )
                            }
                        }
                    }
                }
            }

            // 5. Payment Method Card (Strictly COD & Month-End Credit per PRD)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = NeerColors.SurfaceWhite,
                border = BorderStroke(1.dp, NeerColors.CardStroke),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.payment_method_label),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = NeerColors.TextPrimary
                    )
                    listOf(
                        Triple(PaymentMode.CASH_ON_DELIVERY, R.string.payment_cod, R.string.pay_cod_sub),
                        Triple(PaymentMode.MONTH_END_CREDIT, R.string.payment_credit, R.string.pay_credit_sub)
                    ).forEach { (mode, titleRes, subRes) ->
                        val selected = mode == selectedPayment
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) NeerColors.ActionBlueSoft else NeerColors.CanvasBackground,
                            border = BorderStroke(
                                if (selected) 1.5.dp else 1.dp,
                                if (selected) NeerColors.RoyalCobalt else NeerColors.CardStroke
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { selectedPayment = mode }
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(
                                            if (selected) NeerColors.DeepCobalt else NeerColors.SurfaceWhite
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (mode == PaymentMode.CASH_ON_DELIVERY) {
                                            Icons.Rounded.Payments
                                        } else {
                                            Icons.AutoMirrored.Rounded.ReceiptLong
                                        },
                                        contentDescription = null,
                                        tint = if (selected) NeerColors.LemonVolt else NeerColors.RoyalCobalt,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(titleRes),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (selected) NeerColors.DeepCobalt else NeerColors.TextPrimary
                                    )
                                    Text(
                                        text = stringResource(subRes),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = NeerColors.TextSecondary
                                    )
                                }
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = NeerColors.RoyalCobalt,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 6. Itemized Non-GST Bill Details Card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = NeerColors.SurfaceWhite,
                border = BorderStroke(1.dp, NeerColors.CardStroke),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.bill_details_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = NeerColors.TextPrimary
                        )
                        Text(
                            text = stringResource(R.string.checkout_note_non_gst),
                            style = MaterialTheme.typography.labelSmall,
                            color = NeerColors.TextTertiary
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.item_total_label),
                            style = MaterialTheme.typography.bodyMedium,
                            color = NeerColors.TextSecondary
                        )
                        Text(
                            text = formatInr(totalInr),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = NeerColors.TextPrimary
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.delivery_fee_label),
                            style = MaterialTheme.typography.bodyMedium,
                            color = NeerColors.TextSecondary
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "₹25",
                                style = MaterialTheme.typography.labelMedium,
                                color = NeerColors.TextTertiary,
                                textDecoration = TextDecoration.LineThrough
                            )
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = NeerColors.LemonVolt
                            ) {
                                Text(
                                    text = stringResource(R.string.free_label),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = NeerColors.DeepCobalt,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.handling_fee_label),
                            style = MaterialTheme.typography.bodyMedium,
                            color = NeerColors.TextSecondary
                        )
                        Text(
                            text = stringResource(R.string.free_label),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = NeerColors.RoyalCobalt
                        )
                    }
                    HorizontalDivider(color = NeerColors.CardStroke)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.to_pay_label),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = NeerColors.TextPrimary
                        )
                        Text(
                            text = formatInr(totalInr),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = NeerColors.DeepCobalt
                        )
                    }
                }
            }
        }

        // Docked Bottom Checkout Bar
        Surface(
            color = NeerColors.SurfaceWhite,
            shadowElevation = 10.dp,
            border = BorderStroke(1.dp, NeerColors.CardStroke),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column {
                    Text(
                        text = stringResource(R.string.to_pay_label),
                        style = MaterialTheme.typography.labelSmall,
                        color = NeerColors.TextSecondary
                    )
                    Text(
                        text = formatInr(totalInr),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = NeerColors.DeepCobalt
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            Brush.horizontalGradient(
                                listOf(NeerColors.DeepCobalt, NeerColors.RoyalCobalt)
                            )
                        )
                        .clickable(enabled = totalInr > 0) {
                            val chosenSlot = slots[selectedSlotIndex]
                            onConfirmOrder(address, selectedPayment, chosenSlot.second, chosenSlot.third)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.confirm_order_cta, formatInr(totalInr)),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = null,
                            tint = NeerColors.LemonVolt,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}
