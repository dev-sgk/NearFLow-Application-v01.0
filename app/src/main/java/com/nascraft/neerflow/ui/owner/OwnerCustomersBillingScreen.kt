package com.nascraft.neerflow.ui.owner

import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.nascraft.neerflow.data.model.Customer
import com.nascraft.neerflow.data.repository.ShopSnapshot
import com.nascraft.neerflow.ui.components.NeerFilterChipPill
import com.nascraft.neerflow.ui.components.NeerSegmentPill
import com.nascraft.neerflow.ui.components.PrimaryPillButton
import com.nascraft.neerflow.ui.components.SolidSurfaceCard
import com.nascraft.neerflow.ui.components.StatusChip
import com.nascraft.neerflow.ui.components.formatInr
import com.nascraft.neerflow.ui.theme.NeerColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OwnerCustomersBillingScreen(
    snapshot: ShopSnapshot,
    onAddCustomer: (name: String, phone: String, areaEn: String, address: String, initialCans: Int) -> Unit,
    onRecordPayment: (customerId: String, amountInr: Int, channel: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val lang = snapshot.language
    val context = LocalContext.current
    var showBillingTab by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var filterMode by remember { mutableStateOf(0) } // 0 = All, 1 = With Dues, 2 = Empty Cans
    var showAddCustomerSheet by remember { mutableStateOf(false) }
    var detailCustomer by remember { mutableStateOf<Customer?>(null) }
    var paymentTargetCustomer by remember { mutableStateOf<Customer?>(null) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            NeerSegmentPill(
                label = stringResource(R.string.customers_directory_tab),
                selected = !showBillingTab,
                onClick = { showBillingTab = false },
                modifier = Modifier.weight(1f)
            )
            NeerSegmentPill(
                label = stringResource(R.string.month_end_billing_tab),
                selected = showBillingTab,
                onClick = { showBillingTab = true },
                modifier = Modifier.weight(1f)
            )
        }

        if (!showBillingTab) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    placeholder = { Text(stringResource(R.string.customers_directory_tab)) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = NeerColors.DeepCobalt,
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { showAddCustomerSheet = true }
                ) {
                    Text(
                        text = stringResource(R.string.add_customer_cta),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 16.dp)
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                NeerFilterChipPill(stringResource(R.string.filter_all), filterMode == 0, { filterMode = 0 })
                NeerFilterChipPill(stringResource(R.string.stat_due), filterMode == 1, { filterMode = 1 })
                NeerFilterChipPill(stringResource(R.string.stat_empty), filterMode == 2, { filterMode = 2 })
            }

            val filteredCustomers = remember(snapshot.customers, searchQuery, filterMode) {
                snapshot.customers.filter { c ->
                    val matchesQuery = searchQuery.isBlank() ||
                        c.name.contains(searchQuery, ignoreCase = true) ||
                        c.phone.contains(searchQuery, ignoreCase = true) ||
                        c.area.en.contains(searchQuery, ignoreCase = true)
                    val matchesFilter = when (filterMode) {
                        1 -> c.outstandingBalanceInr > 0
                        2 -> c.emptyCansHeld > 0
                        else -> true
                    }
                    matchesQuery && matchesFilter
                }
            }

            filteredCustomers.forEach { customer ->
                SolidSurfaceCard(
                    onClick = { detailCustomer = customer },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = customer.name.ifBlank { stringResource(R.string.profile_guest_name) },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = NeerColors.TextPrimary
                            )
                            Text(
                                text = listOf(customer.area.resolve(lang), customer.phone)
                                    .filter { it.isNotBlank() }
                                    .joinToString(" • ")
                                    .ifBlank { customer.id },
                                style = MaterialTheme.typography.bodySmall,
                                color = NeerColors.TextSecondary
                            )
                        }
                        if (customer.outstandingBalanceInr > 0) {
                            StatusChip(
                                label = formatInr(customer.outstandingBalanceInr),
                                containerColor = NeerColors.LemonVolt,
                                contentColor = NeerColors.DeepCobalt
                            )
                        } else {
                            StatusChip(
                                label = formatInr(0),
                                containerColor = NeerColors.ActionBlueSoft,
                                contentColor = NeerColors.RoyalCobalt
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "${stringResource(R.string.stat_empty)}: ${customer.emptyCansHeld} • ${stringResource(R.string.stat_cans)}: ${customer.cansThisMonth}",
                        style = MaterialTheme.typography.labelMedium,
                        color = NeerColors.TextSecondary
                    )
                }
            }
        } else {
            // Month-End Billing tab
            val totalOutstanding = snapshot.customers.sumOf { it.outstandingBalanceInr }
            val billableCustomers = snapshot.customers.filter {
                it.outstandingBalanceInr > 0 || it.name.isNotBlank()
            }

            SolidSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.kpi_pending_dues),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = NeerColors.TextPrimary
                    )
                    Text(
                        text = formatInr(totalOutstanding),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = NeerColors.DeepCobalt
                    )
                }
            }

            billableCustomers.forEach { customer ->
                val customerEntries = snapshot.ledgerEntries.filter { it.customerId == customer.id }
                SolidSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = customer.name.ifBlank { stringResource(R.string.role_customer) },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = NeerColors.TextPrimary
                            )
                            Text(
                                text = stringResource(
                                    R.string.ledger_items_summary,
                                    customerEntries.size,
                                    customer.emptyCansHeld
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = NeerColors.TextSecondary
                            )
                        }
                        Text(
                            text = formatInr(customer.outstandingBalanceInr),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (customer.outstandingBalanceInr > 0) NeerColors.DeepCobalt else NeerColors.RoyalCobalt
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = NeerColors.ActionBlueSoft,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(999.dp))
                                .clickable {
                                    val billBody = buildString {
                                        append("${snapshot.shop.name.resolve(lang)} - Monthly Bill\n")
                                        append("Customer: ${customer.name.ifBlank { customer.phone }}\n")
                                        append("Balance Due: ${formatInr(customer.outstandingBalanceInr)}\n")
                                        append("Empty Cans Held: ${customer.emptyCansHeld}\n")
                                        customerEntries.take(5).forEach { entry ->
                                            append("• ${entry.dateLabel}: ${entry.description.resolve(lang)} (${formatInr(entry.amountInr)})\n")
                                        }
                                    }
                                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, billBody)
                                    }
                                    runCatching { context.startActivity(Intent.createChooser(sendIntent, null)) }
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(vertical = 10.dp, horizontal = 10.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Outlined.Share,
                                    contentDescription = null,
                                    tint = NeerColors.DeepCobalt,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = stringResource(R.string.share_bill_cta),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = NeerColors.DeepCobalt
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = NeerColors.DeepCobalt,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(999.dp))
                                .clickable { paymentTargetCustomer = customer }
                        ) {
                            Row(
                                modifier = Modifier.padding(vertical = 10.dp, horizontal = 10.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Outlined.Payments,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = stringResource(R.string.record_payment_cta),
                                    style = MaterialTheme.typography.labelMedium,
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

    if (showAddCustomerSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAddCustomerSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = NeerColors.SurfaceWhite
        ) {
            AddCustomerSheetContent(
                onSave = { name, phone, area, address, cans ->
                    onAddCustomer(name, phone, area, address, cans)
                    showAddCustomerSheet = false
                }
            )
        }
    }

    detailCustomer?.let { target ->
        val freshTarget = snapshot.customers.firstOrNull { it.id == target.id } ?: target
        ModalBottomSheet(
            onDismissRequest = { detailCustomer = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = NeerColors.SurfaceWhite
        ) {
            CustomerDetailSheetContent(
                snapshot = snapshot,
                customer = freshTarget,
                onRecordPayment = { amount, channel ->
                    onRecordPayment(freshTarget.id, amount, channel)
                }
            )
        }
    }

    paymentTargetCustomer?.let { target ->
        val freshTarget = snapshot.customers.firstOrNull { it.id == target.id } ?: target
        ModalBottomSheet(
            onDismissRequest = { paymentTargetCustomer = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = NeerColors.SurfaceWhite
        ) {
            RecordPaymentSheetContent(
                customer = freshTarget,
                onRecord = { amount, channel ->
                    onRecordPayment(freshTarget.id, amount, channel)
                    paymentTargetCustomer = null
                }
            )
        }
    }
}

@Composable
private fun AddCustomerSheetContent(
    onSave: (name: String, phone: String, area: String, address: String, initialCans: Int) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var area by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var cansText by remember { mutableStateOf("0") }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Outlined.PersonAdd, contentDescription = null, tint = NeerColors.DeepCobalt)
            Text(
                text = stringResource(R.string.add_customer_cta),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = NeerColors.TextPrimary
            )
        }

        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text(stringResource(R.string.full_name_label)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = phone,
            onValueChange = { phone = it },
            label = { Text(stringResource(R.string.phone_number_label)) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = area,
            onValueChange = { area = it },
            label = { Text(stringResource(R.string.field_area)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = address,
            onValueChange = { address = it },
            label = { Text(stringResource(R.string.delivery_address_label)) },
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = cansText,
            onValueChange = { input -> cansText = input.filter { it.isDigit() } },
            label = { Text(stringResource(R.string.stat_empty)) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        PrimaryPillButton(
            text = stringResource(R.string.action_continue),
            enabled = name.isNotBlank(),
            onClick = { onSave(name, phone, area, address, cansText.toIntOrNull() ?: 0) },
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun CustomerDetailSheetContent(
    snapshot: ShopSnapshot,
    customer: Customer,
    onRecordPayment: (Int, String) -> Unit
) {
    val lang = snapshot.language
    val entries = snapshot.ledgerEntries.filter { it.customerId == customer.id }
    val orders = snapshot.orders.filter { it.customerId == customer.id }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = customer.name.ifBlank { stringResource(R.string.role_customer) },
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = NeerColors.TextPrimary
        )
        if (customer.address.isNotBlank() || customer.phone.isNotBlank()) {
            Text(
                text = listOf(customer.phone, customer.area.resolve(lang), customer.address)
                    .filter { it.isNotBlank() }
                    .joinToString(" • "),
                style = MaterialTheme.typography.bodySmall,
                color = NeerColors.TextSecondary
            )
        }

        SolidSurfaceCard(modifier = Modifier.fillMaxWidth()) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text(stringResource(R.string.stat_due), style = MaterialTheme.typography.labelSmall, color = NeerColors.TextSecondary)
                    Text(formatInr(customer.outstandingBalanceInr), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = NeerColors.DeepCobalt)
                }
                Column {
                    Text(stringResource(R.string.stat_empty), style = MaterialTheme.typography.labelSmall, color = NeerColors.TextSecondary)
                    Text("${customer.emptyCansHeld}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = NeerColors.TextPrimary)
                }
                Column {
                    Text(stringResource(R.string.stat_cans), style = MaterialTheme.typography.labelSmall, color = NeerColors.TextSecondary)
                    Text("${customer.cansThisMonth}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = NeerColors.TextPrimary)
                }
            }
        }

        RecordPaymentSection(
            defaultAmount = customer.outstandingBalanceInr,
            onRecord = onRecordPayment
        )

        if (entries.isNotEmpty()) {
            Text(
                text = stringResource(R.string.ledger_title),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = NeerColors.TextSecondary
            )
            entries.take(8).forEach { entry ->
                SolidSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(entry.description.resolve(lang), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text(entry.dateLabel, style = MaterialTheme.typography.labelSmall, color = NeerColors.TextSecondary)
                        }
                        Text(
                            text = formatInr(entry.amountInr),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (entry.amountInr < 0) NeerColors.RoyalCobalt else NeerColors.DeepCobalt
                        )
                    }
                }
            }
        }

        if (orders.isNotEmpty()) {
            Text(
                text = "${stringResource(R.string.orders_tab_list)} (${orders.size})",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = NeerColors.TextSecondary
            )
            orders.take(4).forEach { ord ->
                SolidSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${ord.orderNumber} • ${ord.createdAtLabel}", style = MaterialTheme.typography.bodySmall)
                        Text(formatInr(ord.totalInr), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(18.dp))
    }
}

@Composable
private fun RecordPaymentSheetContent(
    customer: Customer,
    onRecord: (Int, String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "${stringResource(R.string.record_payment_cta)} • ${customer.name}",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = NeerColors.TextPrimary
        )
        RecordPaymentSection(
            defaultAmount = customer.outstandingBalanceInr,
            onRecord = onRecord
        )
        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun RecordPaymentSection(
    defaultAmount: Int,
    onRecord: (Int, String) -> Unit
) {
    var amountText by remember(defaultAmount) {
        mutableStateOf(if (defaultAmount > 0) defaultAmount.toString() else "")
    }
    var channel by remember { mutableStateOf("Cash") }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = amountText,
            onValueChange = { input -> amountText = input.filter { it.isDigit() } },
            label = { Text(stringResource(R.string.amount_inr_label)) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NeerFilterChipPill(stringResource(R.string.payment_channel_cash), channel == "Cash", { channel = "Cash" })
            NeerFilterChipPill(stringResource(R.string.payment_channel_upi), channel == "UPI", { channel = "UPI" })
        }
        PrimaryPillButton(
            text = stringResource(R.string.record_payment_cta),
            enabled = (amountText.toIntOrNull() ?: 0) > 0,
            onClick = {
                val amt = amountText.toIntOrNull() ?: 0
                if (amt > 0) {
                    onRecord(amt, channel)
                    amountText = ""
                }
            },
            modifier = Modifier.fillMaxWidth()
        )
    }
}
