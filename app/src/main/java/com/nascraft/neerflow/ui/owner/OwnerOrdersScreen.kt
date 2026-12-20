package com.nascraft.neerflow.ui.owner

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PersonAddAlt1
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nascraft.neerflow.R
import com.nascraft.neerflow.data.model.Order
import com.nascraft.neerflow.data.model.OrderStatus
import com.nascraft.neerflow.data.model.PaymentMode
import com.nascraft.neerflow.data.repository.ShopSnapshot
import com.nascraft.neerflow.ui.components.NeerFilterChipPill
import com.nascraft.neerflow.ui.components.NeerSegmentPill
import com.nascraft.neerflow.ui.components.OrderStatusChip
import com.nascraft.neerflow.ui.components.PrimaryPillButton
import com.nascraft.neerflow.ui.components.SolidSurfaceCard
import com.nascraft.neerflow.ui.components.StatusChip
import com.nascraft.neerflow.ui.components.formatInr
import com.nascraft.neerflow.ui.delivery.DeliveryListScreen
import com.nascraft.neerflow.ui.delivery.DeliverySummaryScreen
import com.nascraft.neerflow.ui.theme.NeerColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OwnerOrdersScreen(
    snapshot: ShopSnapshot,
    onUpdateOrderStatus: (orderId: String, status: OrderStatus, assignedTo: String?) -> Unit,
    onQuickMarkDelivered: (order: Order) -> Unit,
    modifier: Modifier = Modifier,
    initialSection: Int = 0,
    onToggleOfflineMode: (Boolean) -> Unit = {},
    onSyncPending: () -> Unit = {},
    onCompleteDelivery: (orderId: String, emptyCansReturned: Int, cashCollectedInr: Int) -> Unit = { _, _, _ -> }
) {
    val lang = snapshot.language
    val context = LocalContext.current
    var activeSection by remember(initialSection) { mutableIntStateOf(initialSection) }
    var showDeliverySummary by remember { mutableStateOf(false) }
    var statusFilter by remember { mutableStateOf<OrderStatus?>(null) }
    var assigningOrderId by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Unified Orders, Deliveries & Load Sheet selector
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            NeerSegmentPill(
                label = stringResource(R.string.orders_board_tab),
                selected = activeSection == 0,
                onClick = { activeSection = 0 },
                modifier = Modifier.weight(1f)
            )
            NeerSegmentPill(
                label = stringResource(R.string.nav_deliveries),
                selected = activeSection == 1,
                onClick = { activeSection = 1 },
                modifier = Modifier.weight(1f)
            )
            NeerSegmentPill(
                label = stringResource(R.string.load_sheet_tab),
                selected = activeSection == 2,
                onClick = { activeSection = 2 },
                modifier = Modifier.weight(1f)
            )
        }

        when (activeSection) {
            0 -> {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                NeerFilterChipPill(
                    label = stringResource(R.string.filter_all),
                    selected = statusFilter == null,
                    onClick = { statusFilter = null }
                )
                listOf(
                    OrderStatus.PLACED to R.string.status_placed,
                    OrderStatus.CONFIRMED to R.string.status_confirmed,
                    OrderStatus.OUT_FOR_DELIVERY to R.string.status_out_for_delivery,
                    OrderStatus.DELIVERED to R.string.status_delivered
                ).forEach { (status, resId) ->
                    NeerFilterChipPill(
                        label = stringResource(resId),
                        selected = statusFilter == status,
                        onClick = { statusFilter = status }
                    )
                }
            }

            val visibleOrders = remember(snapshot.orders, statusFilter) {
                snapshot.orders.filter { statusFilter == null || it.status == statusFilter }
            }

            if (visibleOrders.isEmpty()) {
                SolidSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = stringResource(R.string.no_orders_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = NeerColors.TextPrimary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.no_deliveries_yet),
                        style = MaterialTheme.typography.bodyMedium,
                        color = NeerColors.TextSecondary
                    )
                }
            } else {
                visibleOrders.forEach { order ->
                    SolidSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${order.customerName.ifBlank { stringResource(R.string.role_customer) }} • ${order.orderNumber}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = NeerColors.TextPrimary
                                )
                                Text(
                                    text = "${order.area.resolve(lang)} • ${order.slotLabel.resolve(lang)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = NeerColors.TextSecondary
                                )
                            }
                            OrderStatusChip(status = order.status)
                        }

                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = order.items.joinToString(", ") {
                                "${it.quantity}× ${it.productName.resolve(lang)}"
                            } + " • ${formatInr(order.totalInr)}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = NeerColors.TextPrimary
                        )

                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StatusChip(
                                label = order.assignedToName ?: stringResource(R.string.assign_driver_label),
                                containerColor = if (order.assignedToName != null) NeerColors.ActionBlueSoft else NeerColors.LemonVolt,
                                contentColor = NeerColors.DeepCobalt,
                                modifier = Modifier.clickable {
                                    assigningOrderId = if (assigningOrderId == order.id) null else order.id
                                }
                            )

                            if (order.status != OrderStatus.DELIVERED && order.status != OrderStatus.CANCELLED) {
                                when (order.status) {
                                    OrderStatus.PLACED -> {
                                        ActionSmallButton(
                                            text = stringResource(R.string.advance_status_confirm),
                                            onClick = {
                                                onUpdateOrderStatus(order.id, OrderStatus.CONFIRMED, order.assignedToName)
                                            }
                                        )
                                    }
                                    OrderStatus.CONFIRMED -> {
                                        ActionSmallButton(
                                            text = stringResource(R.string.advance_status_dispatch),
                                            onClick = {
                                                val driver = order.assignedToName ?: snapshot.staffMembers.firstOrNull()
                                                onUpdateOrderStatus(order.id, OrderStatus.OUT_FOR_DELIVERY, driver)
                                            }
                                        )
                                    }
                                    OrderStatus.OUT_FOR_DELIVERY -> {
                                        ActionSmallButton(
                                            text = stringResource(R.string.mark_delivered_cta),
                                            onClick = { onQuickMarkDelivered(order) }
                                        )
                                    }
                                    else -> Unit
                                }
                            }
                        }

                        if (assigningOrderId == order.id) {
                            Spacer(modifier = Modifier.height(8.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                snapshot.staffMembers.forEach { staff ->
                                    NeerFilterChipPill(
                                        label = staff,
                                        selected = order.assignedToName == staff,
                                        onClick = {
                                            onUpdateOrderStatus(order.id, order.status, staff)
                                            assigningOrderId = null
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
            }
            1 -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    NeerFilterChipPill(
                        label = stringResource(R.string.nav_deliveries),
                        selected = !showDeliverySummary,
                        onClick = { showDeliverySummary = false }
                    )
                    NeerFilterChipPill(
                        label = stringResource(R.string.delivery_summary_toggle),
                        selected = showDeliverySummary,
                        onClick = { showDeliverySummary = true }
                    )
                }
                if (showDeliverySummary) {
                    DeliverySummaryScreen(snapshot = snapshot)
                } else {
                    DeliveryListScreen(
                        snapshot = snapshot,
                        onToggleOfflineMode = onToggleOfflineMode,
                        onSyncPending = onSyncPending,
                        onCompleteDelivery = onCompleteDelivery
                    )
                }
            }
            else -> {
            // Daily Load Sheet grouped by area
            val activeOrders = snapshot.orders.filter {
                it.status != OrderStatus.DELIVERED && it.status != OrderStatus.CANCELLED
            }
            SolidSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = stringResource(R.string.load_sheet_tab),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = NeerColors.TextPrimary
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.load_sheet_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = NeerColors.TextSecondary
                )
            }

            if (activeOrders.isEmpty()) {
                SolidSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = stringResource(R.string.no_deliveries_yet),
                        style = MaterialTheme.typography.bodyMedium,
                        color = NeerColors.TextSecondary
                    )
                }
            } else {
                val byArea = activeOrders.groupBy { it.area.resolve(lang).ifBlank { "-" } }
                val shareLines = StringBuilder("NearFlow Daily Load Sheet\n")
                byArea.forEach { (area, areaOrders) ->
                    val productQuantities = mutableMapOf<String, Int>()
                    areaOrders.forEach { ord ->
                        ord.items.forEach { item ->
                            val pName = item.productName.resolve(lang)
                            productQuantities[pName] = (productQuantities[pName] ?: 0) + item.quantity
                        }
                    }
                    val assignedDrivers = areaOrders.mapNotNull { it.assignedToName }.distinct()

                    shareLines.append("\n[$area] (${areaOrders.size} orders)\n")
                    productQuantities.forEach { (name, qty) ->
                        shareLines.append("• $name: $qty\n")
                    }

                    SolidSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = area,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = NeerColors.DeepCobalt
                            )
                            StatusChip(
                                label = stringResource(R.string.orders_count_badge, areaOrders.size),
                                containerColor = NeerColors.LemonVolt,
                                contentColor = NeerColors.DeepCobalt
                            )
                        }
                        if (assignedDrivers.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    Icons.Outlined.PersonAddAlt1,
                                    contentDescription = null,
                                    tint = NeerColors.RoyalCobalt,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = assignedDrivers.joinToString(", "),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = NeerColors.RoyalCobalt
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        productQuantities.forEach { (name, qty) ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(text = name, style = MaterialTheme.typography.bodyMedium, color = NeerColors.TextPrimary)
                                Text(
                                    text = "$qty",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = NeerColors.DeepCobalt
                                )
                            }
                        }
                    }
                }

                PrimaryPillButton(
                    text = stringResource(R.string.share_invite_cta),
                    leadingIcon = Icons.Outlined.Share,
                    onClick = {
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, shareLines.toString())
                        }
                        runCatching { context.startActivity(Intent.createChooser(intent, null)) }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            }
        }
    }
}

@Composable
private fun ActionSmallButton(
    text: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = NeerColors.DeepCobalt,
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onClick)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
        )
    }
}
