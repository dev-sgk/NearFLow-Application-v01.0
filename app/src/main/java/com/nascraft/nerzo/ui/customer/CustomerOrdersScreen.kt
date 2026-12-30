package com.nascraft.nerzo.ui.customer

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Autorenew
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.nascraft.nerzo.R
import com.nascraft.nerzo.data.model.CategoryArtType
import com.nascraft.nerzo.data.model.Order
import com.nascraft.nerzo.data.model.OrderStatus
import com.nascraft.nerzo.data.model.PaymentMode
import com.nascraft.nerzo.data.model.Product
import com.nascraft.nerzo.data.model.RecurringPlan
import com.nascraft.nerzo.data.repository.ShopSnapshot
import com.nascraft.nerzo.ui.components.OrderProgressStepper
import com.nascraft.nerzo.ui.components.OrderStatusChip
import com.nascraft.nerzo.ui.components.PrimaryPillButton
import com.nascraft.nerzo.ui.components.ProductPhotoArt
import com.nascraft.nerzo.ui.components.SolidSurfaceCard
import com.nascraft.nerzo.ui.components.StatusChip
import com.nascraft.nerzo.ui.components.formatInr
import com.nascraft.nerzo.ui.theme.NeerColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomerOrdersScreen(
    snapshot: ShopSnapshot,
    onBrowseShopClick: () -> Unit,
    onReorder: (Order) -> Unit,
    onCancelOrder: (String) -> Unit,
    onRateOrder: (String, Int) -> Unit,
    onSaveRecurringPlan: (planId: String?, product: Product, qty: Int, dayEn: String, dayTa: String, slotEn: String, slotTa: String) -> Unit,
    onSkipNextRecurring: (String) -> Unit,
    onPauseRecurringForDays: (String, Int?) -> Unit,
    onDeleteRecurringPlan: (String) -> Unit,
    modifier: Modifier = Modifier,
    initialTabRecurring: Boolean = false
) {
    val lang = snapshot.language
    var showRecurringTab by remember(initialTabRecurring) { mutableStateOf(initialTabRecurring) }
    var editingPlan by remember { mutableStateOf<RecurringPlan?>(null) }
    var showCreateSheet by remember { mutableStateOf(false) }

    val customerOrders = snapshot.orders.filter { it.customerId == snapshot.activeCustomerId }
    val customerPlans = snapshot.recurringPlans.filter { it.customerId == snapshot.activeCustomerId }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Segmented toggle: My Orders | Recurring
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = NeerColors.SurfaceWhite,
            border = BorderStroke(1.dp, NeerColors.CardStroke)
        ) {
            Row(modifier = Modifier.padding(4.dp)) {
                listOf(
                    false to R.string.orders_tab_list,
                    true to R.string.orders_tab_recurring
                ).forEach { (isRec, resId) ->
                    val selected = showRecurringTab == isRec
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) NeerColors.DeepCobalt else Color.Transparent,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { showRecurringTab = isRec }
                    ) {
                        Text(
                            text = stringResource(resId),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = if (selected) Color.White else NeerColors.TextSecondary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(vertical = 10.dp)
                        )
                    }
                }
            }
        }

        if (!showRecurringTab) {
            // Orders list + tracking + 1-tap reorder + rating
            if (customerOrders.isEmpty()) {
                SolidSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ReceiptLong,
                            contentDescription = null,
                            tint = NeerColors.SkyCornflower,
                            modifier = Modifier.size(44.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = stringResource(R.string.no_orders_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = NeerColors.TextPrimary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.no_orders_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = NeerColors.TextSecondary,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        PrimaryPillButton(
                            text = stringResource(R.string.browse_shop_cta),
                            onClick = onBrowseShopClick
                        )
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    customerOrders.forEach { order ->
                        OrderCard(
                            order = order,
                            language = lang,
                            onReorder = { onReorder(order) },
                            onCancel = { onCancelOrder(order.id) },
                            onRate = { stars -> onRateOrder(order.id, stars) }
                        )
                    }
                }
            }
        } else {
            // Recurring schedules tab
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.weekly_plan_banner_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = NeerColors.TextPrimary
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = NeerColors.LemonVolt,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            editingPlan = null
                            showCreateSheet = true
                        }
                ) {
                    Text(
                        text = "+ ${stringResource(R.string.create_plan_cta)}",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = NeerColors.DeepCobalt,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    )
                }
            }

            if (customerPlans.isEmpty()) {
                SolidSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Autorenew,
                            contentDescription = null,
                            tint = NeerColors.RoyalCobalt,
                            modifier = Modifier.size(44.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = stringResource(R.string.no_recurring_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = NeerColors.TextPrimary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.no_recurring_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = NeerColors.TextSecondary,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        PrimaryPillButton(
                            text = stringResource(R.string.create_plan_cta),
                            onClick = {
                                editingPlan = null
                                showCreateSheet = true
                            }
                        )
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    customerPlans.forEach { plan ->
                        RecurringPlanCard(
                            plan = plan,
                            language = lang,
                            onEdit = {
                                editingPlan = plan
                                showCreateSheet = true
                            },
                            onSkipNext = { onSkipNextRecurring(plan.id) },
                            onTogglePause7d = {
                                if (plan.isPaused) onPauseRecurringForDays(plan.id, null)
                                else onPauseRecurringForDays(plan.id, 7)
                            },
                            onDelete = { onDeleteRecurringPlan(plan.id) }
                        )
                    }
                }
            }
        }
    }

    if (showCreateSheet) {
        ModalBottomSheet(
            onDismissRequest = { showCreateSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = NeerColors.SurfaceWhite
        ) {
            RecurringPlanEditorSheet(
                products = snapshot.products,
                existingPlan = editingPlan,
                language = lang,
                onSave = { product, qty, dayEn, dayTa, slotEn, slotTa ->
                    onSaveRecurringPlan(editingPlan?.id, product, qty, dayEn, dayTa, slotEn, slotTa)
                    showCreateSheet = false
                }
            )
        }
    }
}

@Composable
private fun OrderCard(
    order: Order,
    language: com.nascraft.nerzo.data.model.AppLanguage,
    onReorder: () -> Unit,
    onCancel: () -> Unit,
    onRate: (Int) -> Unit
) {
    val isActive = order.status == OrderStatus.PLACED ||
        order.status == OrderStatus.CONFIRMED ||
        order.status == OrderStatus.OUT_FOR_DELIVERY

    SolidSurfaceCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "${order.orderNumber} • ${order.createdAtLabel}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = NeerColors.TextPrimary
                )
                Text(
                    text = order.slotLabel.resolve(language),
                    style = MaterialTheme.typography.labelMedium,
                    color = NeerColors.TextSecondary
                )
            }
            OrderStatusChip(status = order.status)
        }

        Spacer(modifier = Modifier.height(10.dp))
        order.items.forEach { item ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${item.quantity} × ${item.productName.resolve(language)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = NeerColors.TextPrimary
                )
                Text(
                    text = formatInr(item.lineTotalInr),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = NeerColors.TextPrimary
                )
            }
        }

        if (isActive) {
            Spacer(modifier = Modifier.height(12.dp))
            OrderProgressStepper(status = order.status)
        }

        HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp), color = NeerColors.CardStroke)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = formatInr(order.totalInr),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = NeerColors.DeepCobalt
                )
                Text(
                    text = stringResource(
                        if (order.paymentMode == PaymentMode.CASH_ON_DELIVERY) {
                            R.string.payment_cod
                        } else {
                            R.string.payment_credit
                        }
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = NeerColors.TextSecondary
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (order.status == OrderStatus.PLACED) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = NeerColors.NeutralSlateSoft,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onCancel)
                    ) {
                        Text(
                            text = stringResource(R.string.cancel_order_cta),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = NeerColors.TextSecondary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = NeerColors.ActionBlueSoft,
                    border = BorderStroke(1.dp, NeerColors.RoyalCobalt),
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onReorder)
                ) {
                    Text(
                        text = stringResource(R.string.reorder_cta),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = NeerColors.RoyalCobalt,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }
            }
        }

        if (order.status == OrderStatus.DELIVERED) {
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = stringResource(R.string.rate_delivery_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = NeerColors.TextSecondary
                )
                Spacer(modifier = Modifier.width(4.dp))
                (1..5).forEach { star ->
                    val filled = (order.rating ?: 0) >= star
                    Icon(
                        imageVector = if (filled) Icons.Outlined.Star else Icons.Outlined.StarBorder,
                        contentDescription = "$star",
                        tint = if (filled) NeerColors.RoyalCobalt else NeerColors.TextTertiary,
                        modifier = Modifier
                            .size(22.dp)
                            .clickable { onRate(star) }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RecurringPlanCard(
    plan: RecurringPlan,
    language: com.nascraft.nerzo.data.model.AppLanguage,
    onEdit: () -> Unit,
    onSkipNext: () -> Unit,
    onTogglePause7d: () -> Unit,
    onDelete: () -> Unit
) {
    SolidSurfaceCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFFF0F4FC)),
                contentAlignment = Alignment.Center
            ) {
                ProductPhotoArt(
                    productId = plan.productId,
                    fallbackCategory = CategoryArtType.WATER_CANS,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(4.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = plan.scheduleLabel.resolve(language),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = NeerColors.TextPrimary
                )
                Text(
                    text = plan.nextDeliveryLabel.resolve(language),
                    style = MaterialTheme.typography.bodyMedium,
                    color = NeerColors.TextSecondary
                )
            }
            StatusChip(
                label = stringResource(
                    when {
                        plan.isPaused -> R.string.paused_pass_badge
                        plan.skippedNext -> R.string.unskip_next_cta
                        else -> R.string.active_pass_badge
                    }
                ),
                containerColor = NeerColors.LemonVolt,
                contentColor = NeerColors.DeepCobalt
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PlanActionPill(label = stringResource(R.string.edit_plan_cta), onClick = onEdit)
            PlanActionPill(
                label = stringResource(
                    if (plan.skippedNext) R.string.unskip_next_cta else R.string.skip_next_cta
                ),
                onClick = onSkipNext
            )
            PlanActionPill(
                label = stringResource(
                    if (plan.isPaused) R.string.resume_label else R.string.pause_7_days
                ),
                onClick = onTogglePause7d
            )
            PlanActionPill(label = stringResource(R.string.delete_plan_cta), onClick = onDelete)
        }
    }
}

@Composable
private fun PlanActionPill(label: String, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = NeerColors.NeutralSlateSoft,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = NeerColors.DeepCobalt,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
        )
    }
}

@Composable
private fun RecurringPlanEditorSheet(
    products: List<Product>,
    existingPlan: RecurringPlan?,
    language: com.nascraft.nerzo.data.model.AppLanguage,
    onSave: (Product, Int, String, String, String, String) -> Unit
) {
    val canProducts = products.filter { it.categoryId == "cat_cans" }.ifEmpty { products }
    if (canProducts.isEmpty()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "No products available yet to schedule.",
                style = MaterialTheme.typography.bodyMedium,
                color = NeerColors.TextSecondary
            )
        }
        return
    }
    var selectedProduct by remember(existingPlan) {
        mutableStateOf(
            canProducts.firstOrNull { it.id == existingPlan?.productId } ?: canProducts.first()
        )
    }
    var qty by remember(existingPlan) { mutableIntStateOf(existingPlan?.quantity ?: 5) }
    var selectedDayIdx by remember { mutableIntStateOf(0) }
    var selectedSlotIdx by remember { mutableIntStateOf(0) }

    val days = listOf(
        Triple(R.string.day_monday, "Every Monday", "திங்கள் தோறும்"),
        Triple(R.string.day_wednesday, "Every Wednesday", "புதன் தோறும்"),
        Triple(R.string.day_saturday, "Every Saturday", "சனி தோறும்")
    )
    val slots = listOf(
        Triple(R.string.slot_morning, "Morning 7–9 AM", "காலை 7–9 மணி"),
        Triple(R.string.slot_evening, "Evening 5–7 PM", "மாலை 5–7 மணி")
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp)
    ) {
        Text(
            text = stringResource(R.string.plan_editor_title),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = NeerColors.TextPrimary
        )
        Spacer(modifier = Modifier.height(14.dp))

        Text(
            text = stringResource(R.string.select_product_label),
            style = MaterialTheme.typography.labelLarge,
            color = NeerColors.TextSecondary
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            canProducts.take(2).forEach { prod ->
                val selected = prod.id == selectedProduct.id
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (selected) NeerColors.ActionBlueSoft else NeerColors.NeutralSlateSoft,
                    border = BorderStroke(1.dp, if (selected) NeerColors.RoyalCobalt else Color.Transparent),
                    modifier = Modifier
                        .weight(1f)
                        .clickable { selectedProduct = prod }
                ) {
                    Text(
                        text = prod.name.resolve(language),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) NeerColors.DeepCobalt else NeerColors.TextPrimary,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.quantity_label),
                style = MaterialTheme.typography.labelLarge,
                color = NeerColors.TextSecondary
            )
            Surface(shape = RoundedCornerShape(10.dp), color = NeerColors.DeepCobalt) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Remove,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier
                            .size(24.dp)
                            .clickable { if (qty > 1) qty-- }
                            .padding(2.dp)
                    )
                    Text(
                        text = "$qty",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )
                    Icon(
                        imageVector = Icons.Outlined.Add,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier
                            .size(24.dp)
                            .clickable { if (qty < 20) qty++ }
                            .padding(2.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = stringResource(R.string.repeat_day_label),
            style = MaterialTheme.typography.labelLarge,
            color = NeerColors.TextSecondary
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            days.forEachIndexed { idx, (resId, _, _) ->
                val selected = idx == selectedDayIdx
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (selected) NeerColors.ActionBlueSoft else NeerColors.NeutralSlateSoft,
                    border = BorderStroke(1.dp, if (selected) NeerColors.RoyalCobalt else Color.Transparent),
                    modifier = Modifier
                        .weight(1f)
                        .clickable { selectedDayIdx = idx }
                ) {
                    Text(
                        text = stringResource(resId),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) NeerColors.DeepCobalt else NeerColors.TextPrimary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = stringResource(R.string.delivery_slot_label),
            style = MaterialTheme.typography.labelLarge,
            color = NeerColors.TextSecondary
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            slots.forEachIndexed { idx, (resId, _, _) ->
                val selected = idx == selectedSlotIdx
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (selected) NeerColors.ActionBlueSoft else NeerColors.NeutralSlateSoft,
                    border = BorderStroke(1.dp, if (selected) NeerColors.RoyalCobalt else Color.Transparent),
                    modifier = Modifier
                        .weight(1f)
                        .clickable { selectedSlotIdx = idx }
                ) {
                    Text(
                        text = stringResource(resId),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) NeerColors.DeepCobalt else NeerColors.TextPrimary,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(18.dp))
        PrimaryPillButton(
            text = stringResource(R.string.save_plan_cta),
            onClick = {
                val d = days[selectedDayIdx]
                val s = slots[selectedSlotIdx]
                onSave(selectedProduct, qty, d.second, d.third, s.second, s.third)
            },
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(20.dp))
    }
}
