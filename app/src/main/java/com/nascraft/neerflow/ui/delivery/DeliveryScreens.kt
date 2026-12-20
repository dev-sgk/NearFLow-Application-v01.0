package com.nascraft.neerflow.ui.delivery

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.LocalShipping
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.nascraft.neerflow.R
import com.nascraft.neerflow.data.model.Order
import com.nascraft.neerflow.data.model.OrderStatus
import com.nascraft.neerflow.data.model.PaymentMode
import com.nascraft.neerflow.data.repository.ShopSnapshot
import com.nascraft.neerflow.ui.components.NeerFilterChipPill
import com.nascraft.neerflow.ui.components.OrderStatusChip
import com.nascraft.neerflow.ui.components.PrimaryPillButton
import com.nascraft.neerflow.ui.components.SolidSurfaceCard
import com.nascraft.neerflow.ui.components.StatusChip
import com.nascraft.neerflow.ui.components.formatInr
import com.nascraft.neerflow.ui.theme.NeerColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeliveryListScreen(
    snapshot: ShopSnapshot,
    onToggleOfflineMode: (Boolean) -> Unit,
    onSyncPending: () -> Unit,
    onCompleteDelivery: (orderId: String, emptyCansReturned: Int, cashCollectedInr: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val lang = snapshot.language
    val context = LocalContext.current
    val activeOrders = snapshot.orders.filter { it.status != OrderStatus.CANCELLED }
    val pendingSyncIds = snapshot.pendingOfflineDeliveries.map { it.orderId }.toSet()

    val areaLabels = remember(activeOrders, lang) {
        activeOrders.map { it.area.resolve(lang).ifBlank { "-" } }.distinct()
    }
    var selectedArea by remember { mutableStateOf<String?>(null) }
    var selectedOrderForDetail by remember { mutableStateOf<Order?>(null) }

    val filteredOrders = remember(activeOrders, selectedArea, lang) {
        activeOrders
            .filter { order ->
                selectedArea == null || order.area.resolve(lang).ifBlank { "-" } == selectedArea
            }
            .sortedWith(
                compareBy<Order> { it.status == OrderStatus.DELIVERED }
                    .thenBy { it.area.resolve(lang) }
            )
    }

    val groupedByArea = remember(filteredOrders, lang) {
        filteredOrders.groupBy { it.area.resolve(lang).ifBlank { "-" } }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Offline simulation & pending sync control card
        SolidSurfaceCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CloudOff,
                        contentDescription = null,
                        tint = if (snapshot.isDeliveryOfflineMode) NeerColors.DeepCobalt else NeerColors.TextSecondary
                    )
                    Text(
                        text = stringResource(R.string.delivery_offline_toggle),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = NeerColors.TextPrimary
                    )
                }
                Switch(
                    checked = snapshot.isDeliveryOfflineMode,
                    onCheckedChange = onToggleOfflineMode,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = NeerColors.DeepCobalt
                    )
                )
            }

            if (snapshot.isDeliveryOfflineMode || snapshot.pendingOfflineDeliveries.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = NeerColors.LemonVolt,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(
                                R.string.delivery_offline_banner,
                                snapshot.pendingOfflineDeliveries.size
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = NeerColors.DeepCobalt,
                            modifier = Modifier.weight(1f)
                        )
                        if (snapshot.pendingOfflineDeliveries.isNotEmpty()) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = NeerColors.DeepCobalt,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable { onSyncPending() }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.CloudSync,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.sync_now_cta),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Area filter chips
        if (areaLabels.size > 1) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                NeerFilterChipPill(
                    label = stringResource(R.string.filter_all),
                    selected = selectedArea == null,
                    onClick = { selectedArea = null }
                )
                areaLabels.forEach { area ->
                    NeerFilterChipPill(
                        label = area,
                        selected = selectedArea == area,
                        onClick = { selectedArea = area }
                    )
                }
            }
        }

        if (filteredOrders.isEmpty()) {
            SolidSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.LocalShipping,
                        contentDescription = null,
                        tint = NeerColors.RoyalCobalt,
                        modifier = Modifier.size(28.dp)
                    )
                    Column {
                        Text(
                            text = stringResource(R.string.nav_deliveries),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = NeerColors.TextPrimary
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = stringResource(R.string.no_deliveries_yet),
                            style = MaterialTheme.typography.bodyMedium,
                            color = NeerColors.TextSecondary
                        )
                    }
                }
            }
        } else {
            groupedByArea.forEach { (areaName, ordersInArea) ->
                Text(
                    text = "$areaName (${ordersInArea.size})",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = NeerColors.DeepCobalt,
                    modifier = Modifier.padding(top = 4.dp, start = 4.dp)
                )

                ordersInArea.forEach { order ->
                    val isQueuedSync = order.id in pendingSyncIds
                    val isDelivered = order.status == OrderStatus.DELIVERED
                    SolidSurfaceCard(
                        onClick = if (!isDelivered) {
                            { selectedOrderForDetail = order }
                        } else null,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = order.customerName.ifBlank { stringResource(R.string.role_customer) },
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = NeerColors.TextPrimary
                                )
                                Text(
                                    text = "${order.orderNumber} • ${order.slotLabel.resolve(lang)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = NeerColors.TextSecondary
                                )
                            }
                            if (isQueuedSync) {
                                StatusChip(
                                    label = stringResource(R.string.pending_sync_badge),
                                    containerColor = NeerColors.LemonVolt,
                                    contentColor = NeerColors.DeepCobalt
                                )
                            } else {
                                OrderStatusChip(status = order.status)
                            }
                        }

                        if (order.address.isNotBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = order.address,
                                style = MaterialTheme.typography.bodyMedium,
                                color = NeerColors.TextSecondary
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        val itemSummary = order.items.joinToString(", ") {
                            "${it.quantity}× ${it.productName.resolve(lang)}"
                        }
                        Text(
                            text = itemSummary,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = NeerColors.TextPrimary
                        )

                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val payLabel = if (order.paymentMode == PaymentMode.CASH_ON_DELIVERY) {
                                stringResource(R.string.payment_cod)
                            } else {
                                stringResource(R.string.payment_credit)
                            }
                            Text(
                                text = "${formatInr(order.totalInr)} • $payLabel",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = NeerColors.RoyalCobalt
                            )
                        }

                        if (!isDelivered) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        val intent = Intent(Intent.ACTION_DIAL).apply {
                                            data = Uri.parse("tel:${order.customerPhone}")
                                        }
                                        runCatching { context.startActivity(intent) }
                                    },
                                    enabled = order.customerPhone.isNotBlank(),
                                    shape = RoundedCornerShape(999.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Call,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = stringResource(R.string.call_customer_cta),
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }

                                OutlinedButton(
                                    onClick = {
                                        val q = Uri.encode("${order.address} ${order.area.resolve(lang)}")
                                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=$q"))
                                        runCatching { context.startActivity(intent) }
                                    },
                                    shape = RoundedCornerShape(999.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Map,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = stringResource(R.string.map_directions_cta),
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }

                                PrimaryPillButton(
                                    text = stringResource(R.string.mark_delivered_cta),
                                    onClick = { selectedOrderForDetail = order },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    selectedOrderForDetail?.let { order ->
        ModalBottomSheet(
            onDismissRequest = { selectedOrderForDetail = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = NeerColors.SurfaceWhite
        ) {
            DeliveryCompletionSheetContent(
                order = order,
                language = lang,
                onConfirm = { empties, cash ->
                    onCompleteDelivery(order.id, empties, cash)
                    selectedOrderForDetail = null
                }
            )
        }
    }
}

@Composable
private fun DeliveryCompletionSheetContent(
    order: Order,
    language: com.nascraft.neerflow.data.model.AppLanguage,
    onConfirm: (emptyCansReturned: Int, cashCollectedInr: Int) -> Unit
) {
    val cansInOrder = order.items.filter { it.productId.contains("can") }.sumOf { it.quantity }
    var emptyCansReturned by remember(order.id) { mutableIntStateOf(cansInOrder) }
    val defaultCash = if (order.paymentMode == PaymentMode.CASH_ON_DELIVERY) order.totalInr else 0
    var cashText by remember(order.id) { mutableStateOf(defaultCash.toString()) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "${order.customerName.ifBlank { order.orderNumber }} • ${order.orderNumber}",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = NeerColors.TextPrimary
        )
        if (order.address.isNotBlank()) {
            Text(
                text = "${order.area.resolve(language)} • ${order.address}",
                style = MaterialTheme.typography.bodyMedium,
                color = NeerColors.TextSecondary
            )
        }

        SolidSurfaceCard(modifier = Modifier.fillMaxWidth()) {
            order.items.forEach { item ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "${item.quantity}× ${item.productName.resolve(language)}",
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
        }

        // Empty cans returned stepper (large 48dp touch targets)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.empty_cans_returned_label),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = NeerColors.TextPrimary,
                modifier = Modifier.weight(1f)
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = NeerColors.ActionBlueSoft,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable { if (emptyCansReturned > 0) emptyCansReturned-- }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Outlined.Remove, contentDescription = null, tint = NeerColors.DeepCobalt)
                    }
                }
                Text(
                    text = "$emptyCansReturned",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = NeerColors.DeepCobalt
                )
                Surface(
                    shape = CircleShape,
                    color = NeerColors.ActionBlueSoft,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable { emptyCansReturned++ }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Outlined.Add, contentDescription = null, tint = NeerColors.DeepCobalt)
                    }
                }
            }
        }

        OutlinedTextField(
            value = cashText,
            onValueChange = { input -> cashText = input.filter { it.isDigit() } },
            label = { Text(stringResource(R.string.cash_collected_label)) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NeerFilterChipPill(
                label = "₹0 (${stringResource(R.string.payment_credit)})",
                selected = cashText == "0",
                onClick = { cashText = "0" }
            )
            NeerFilterChipPill(
                label = formatInr(order.totalInr),
                selected = cashText == order.totalInr.toString(),
                onClick = { cashText = order.totalInr.toString() }
            )
        }

        PrimaryPillButton(
            text = stringResource(R.string.confirm_delivery_cta),
            onClick = {
                val cashAmount = cashText.toIntOrNull() ?: 0
                onConfirm(emptyCansReturned, cashAmount)
            },
            leadingIcon = Icons.Outlined.CheckCircle,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
fun DeliverySummaryScreen(
    snapshot: ShopSnapshot,
    modifier: Modifier = Modifier
) {
    val lang = snapshot.language
    val activeOrders = snapshot.orders.filter { it.status != OrderStatus.CANCELLED }
    val delivered = activeOrders.filter { it.status == OrderStatus.DELIVERED }
    val pending = activeOrders.filter { it.status != OrderStatus.DELIVERED }
    val totalCash = delivered.sumOf { it.cashCollectedInr }
    val totalEmpties = delivered.sumOf { it.emptyCansReturned }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = Color.Transparent
        ) {
            Column(
                modifier = Modifier
                    .background(NeerColors.HeroHeaderGradient)
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = stringResource(R.string.daily_summary_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    SummaryMetric(
                        value = "${delivered.size}",
                        label = stringResource(R.string.summary_completed_count)
                    )
                    SummaryMetric(
                        value = "${pending.size}",
                        label = stringResource(R.string.summary_pending_count)
                    )
                    SummaryMetric(
                        value = formatInr(totalCash),
                        label = stringResource(R.string.summary_cash_collected)
                    )
                    SummaryMetric(
                        value = "$totalEmpties",
                        label = stringResource(R.string.summary_cans_collected)
                    )
                }
            }
        }

        if (delivered.isEmpty()) {
            SolidSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = stringResource(R.string.no_deliveries_yet),
                    style = MaterialTheme.typography.bodyMedium,
                    color = NeerColors.TextSecondary
                )
            }
        } else {
            delivered.forEach { order ->
                SolidSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "${order.customerName} (${order.orderNumber})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = NeerColors.TextPrimary
                            )
                            Text(
                                text = "${order.area.resolve(lang)} • ${stringResource(R.string.cans_returned_summary, order.emptyCansReturned)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = NeerColors.TextSecondary
                            )
                        }
                        Text(
                            text = formatInr(order.cashCollectedInr),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = NeerColors.RoyalCobalt
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryMetric(value: String, label: String) {
    Column {
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = NeerColors.LemonVolt
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = NeerColors.TextOnBlueMuted
        )
    }
}
