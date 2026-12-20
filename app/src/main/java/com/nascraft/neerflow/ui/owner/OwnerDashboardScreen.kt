package com.nascraft.neerflow.ui.owner

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.LocalShipping
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.RocketLaunch
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.outlined.WarningAmber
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nascraft.neerflow.R
import com.nascraft.neerflow.data.model.OrderStatus
import com.nascraft.neerflow.data.repository.ShopSnapshot
import com.nascraft.neerflow.ui.components.PrimaryPillButton
import com.nascraft.neerflow.ui.components.SolidSurfaceCard
import com.nascraft.neerflow.ui.components.StatusChip
import com.nascraft.neerflow.ui.components.formatInr
import com.nascraft.neerflow.ui.theme.NeerColors

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun OwnerDashboardScreen(
    snapshot: ShopSnapshot,
    onNavigateOrders: () -> Unit,
    onNavigateCustomers: () -> Unit,
    onNavigateStock: () -> Unit,
    onUpgradePlanClick: () -> Unit,
    onAddStaff: (String) -> Unit,
    onSaveShopDetails: (nameEn: String, nameTa: String, areaEn: String, areaTa: String, address: String, phone: String) -> Unit,
    modifier: Modifier = Modifier,
    onNavigateDeliveries: () -> Unit = onNavigateOrders,
    onOpenSetupSheet: () -> Unit = onUpgradePlanClick
) {
    val lang = snapshot.language
    val activeOrders = snapshot.orders.filter { it.status != OrderStatus.CANCELLED }
    val pendingDeliveryCount = activeOrders.count { it.status != OrderStatus.DELIVERED }
    val completedSetupCount = snapshot.onboardingSteps.count { it.isDone }
    val totalSetupSteps = snapshot.onboardingSteps.size
    val revenueInr = activeOrders.sumOf { it.totalInr }
    val expensesInr = snapshot.expenses.sumOf { it.amountInr }
    val pendingDues = snapshot.customers.sumOf { it.outstandingBalanceInr }
    val lowStockCount = snapshot.products.count { it.isLowStock }
    val expiryAlertCount = snapshot.products.count { it.isExpiringSoon }

    var showReportsSheet by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Cobalt Hero Banner + Trial Countdown + Main KPIs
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = snapshot.shop.name.resolve(lang),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = "${snapshot.shop.code} • ${snapshot.shop.area.resolve(lang)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = NeerColors.TextOnBlueMuted
                        )
                    }
                    StatusChip(
                        label = stringResource(
                            R.string.trial_banner_label,
                            snapshot.shop.subscriptionPlanName,
                            snapshot.shop.trialDaysRemaining
                        ),
                        containerColor = NeerColors.LemonVolt,
                        contentColor = NeerColors.DeepCobalt,
                        modifier = Modifier.clickable(onClick = onUpgradePlanClick)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    HeroKpi(
                        value = "${activeOrders.size}",
                        label = stringResource(R.string.kpi_today_orders)
                    )
                    HeroKpi(
                        value = formatInr(revenueInr),
                        label = stringResource(R.string.kpi_revenue)
                    )
                    HeroKpi(
                        value = formatInr(pendingDues),
                        label = stringResource(R.string.kpi_pending_dues)
                    )
                }
            }
        }

        // Low stock & Expiry Alert Cards
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SolidSurfaceCard(
                onClick = onNavigateStock,
                modifier = Modifier.weight(1f)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Inventory2,
                        contentDescription = null,
                        tint = NeerColors.DeepCobalt,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.kpi_low_stock),
                        style = MaterialTheme.typography.labelMedium,
                        color = NeerColors.TextSecondary
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "$lowStockCount",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (lowStockCount > 0) NeerColors.DeepCobalt else NeerColors.TextPrimary
                )
            }

            SolidSurfaceCard(
                onClick = onNavigateStock,
                modifier = Modifier.weight(1f)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.WarningAmber,
                        contentDescription = null,
                        tint = NeerColors.RoyalCobalt,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.kpi_expiry_alerts),
                        style = MaterialTheme.typography.labelMedium,
                        color = NeerColors.TextSecondary
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "$expiryAlertCount",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (expiryAlertCount > 0) NeerColors.DeepCobalt else NeerColors.TextPrimary
                )
            }
        }

        // Quick Actions (Profit/Reports & Shop QR/Settings)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SolidSurfaceCard(
                onClick = { showReportsSheet = true },
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Assessment,
                    contentDescription = null,
                    tint = NeerColors.RoyalCobalt
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.reports_cta),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = NeerColors.TextPrimary
                )
                Text(
                    text = "${stringResource(R.string.net_profit_label)}: ${formatInr(revenueInr - expensesInr)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = NeerColors.RoyalCobalt
                )
            }

            SolidSurfaceCard(
                onClick = { showSettingsSheet = true },
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Outlined.QrCode2,
                    contentDescription = null,
                    tint = NeerColors.DeepCobalt
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.shop_settings_cta),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = NeerColors.TextPrimary
                )
                Text(
                    text = "${snapshot.staffMembers.size} ${stringResource(R.string.staff_team_title)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = NeerColors.TextSecondary
                )
            }
        }

        // Quick navigation strip: Orders, Deliveries & Month-End Bills
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SolidSurfaceCard(
                onClick = onNavigateDeliveries,
                modifier = Modifier.weight(1f)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.LocalShipping,
                        contentDescription = null,
                        tint = NeerColors.RoyalCobalt,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.owner_deliveries_cta),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = NeerColors.DeepCobalt
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.owner_deliveries_sub, pendingDeliveryCount),
                    style = MaterialTheme.typography.bodySmall,
                    color = NeerColors.TextSecondary
                )
            }
            SolidSurfaceCard(
                onClick = onNavigateCustomers,
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = stringResource(R.string.month_end_billing_tab),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = NeerColors.DeepCobalt
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "${snapshot.customers.size} ${stringResource(R.string.customers_directory_tab)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = NeerColors.TextSecondary
                )
            }
        }

        // Merged Onboarding: Shop Setup Wizard & Launch Checklist Card
        SolidSurfaceCard(
            onClick = onOpenSetupSheet,
            modifier = Modifier.fillMaxWidth()
        ) {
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
                        imageVector = Icons.Outlined.RocketLaunch,
                        contentDescription = null,
                        tint = NeerColors.DeepCobalt,
                        modifier = Modifier.size(22.dp)
                    )
                    Column {
                        Text(
                            text = stringResource(R.string.owner_setup_cta),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = NeerColors.TextPrimary
                        )
                        Text(
                            text = stringResource(
                                R.string.owner_setup_progress_sub,
                                completedSetupCount,
                                totalSetupSteps
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = NeerColors.TextSecondary
                        )
                    }
                }
                StatusChip(
                    label = "$completedSetupCount/$totalSetupSteps",
                    containerColor = if (completedSetupCount == totalSetupSteps) {
                        NeerColors.LemonVolt
                    } else {
                        NeerColors.ActionBlueSoft
                    },
                    contentColor = NeerColors.DeepCobalt
                )
            }
        }
    }

    if (showReportsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showReportsSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = NeerColors.SurfaceWhite
        ) {
            OwnerReportsSheetContent(
                snapshot = snapshot,
                revenueInr = revenueInr,
                expensesInr = expensesInr
            )
        }
    }

    if (showSettingsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showSettingsSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = NeerColors.SurfaceWhite
        ) {
            OwnerShopSettingsSheetContent(
                snapshot = snapshot,
                onAddStaff = onAddStaff,
                onSaveShopDetails = { nameEn, nameTa, areaEn, areaTa, address, phone ->
                    onSaveShopDetails(nameEn, nameTa, areaEn, areaTa, address, phone)
                    showSettingsSheet = false
                }
            )
        }
    }
}

@Composable
private fun HeroKpi(value: String, label: String) {
    Column {
        Text(
            text = value,
            style = MaterialTheme.typography.headlineSmall,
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

@Composable
private fun OwnerReportsSheetContent(
    snapshot: ShopSnapshot,
    revenueInr: Int,
    expensesInr: Int
) {
    val lang = snapshot.language
    val activeOrders = snapshot.orders.filter { it.status != OrderStatus.CANCELLED }
    val areaTotals = activeOrders
        .groupBy { it.area.resolve(lang).ifBlank { "-" } }
        .mapValues { (_, list) -> list.sumOf { it.totalInr } }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = stringResource(R.string.reports_profit_title),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = NeerColors.TextPrimary
        )

        SolidSurfaceCard(modifier = Modifier.fillMaxWidth()) {
            ReportRow(stringResource(R.string.kpi_revenue), formatInr(revenueInr), NeerColors.RoyalCobalt)
            Spacer(modifier = Modifier.height(6.dp))
            ReportRow(stringResource(R.string.expenses_total_label), "- ${formatInr(expensesInr)}", NeerColors.TextSecondary)
            Spacer(modifier = Modifier.height(8.dp))
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = NeerColors.LemonVolt,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.net_profit_label),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = NeerColors.DeepCobalt
                    )
                    Text(
                        text = formatInr(revenueInr - expensesInr),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = NeerColors.DeepCobalt
                    )
                }
            }
        }

        if (areaTotals.isNotEmpty()) {
            Text(
                text = stringResource(R.string.by_area_label),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = NeerColors.TextSecondary
            )
            SolidSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                areaTotals.entries.forEach { (area, total) ->
                    ReportRow(area, formatInr(total), NeerColors.TextPrimary)
                    Spacer(modifier = Modifier.height(4.dp))
                }
            }
        }

        if (snapshot.expenses.isNotEmpty()) {
            Text(
                text = stringResource(R.string.expenses_total_label),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = NeerColors.TextSecondary
            )
            snapshot.expenses.forEach { exp ->
                SolidSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                    ReportRow(exp.category.resolve(lang), formatInr(exp.amountInr), NeerColors.DeepCobalt)
                    if (exp.note.isNotBlank()) {
                        Text(
                            text = "${exp.dateLabel} • ${exp.note}",
                            style = MaterialTheme.typography.bodySmall,
                            color = NeerColors.TextSecondary
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(20.dp))
    }
}

@Composable
private fun ReportRow(label: String, value: String, valueColor: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyMedium, color = NeerColors.TextPrimary)
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold,
            color = valueColor
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OwnerShopSettingsSheetContent(
    snapshot: ShopSnapshot,
    onAddStaff: (String) -> Unit,
    onSaveShopDetails: (String, String, String, String, String, String) -> Unit
) {
    val context = LocalContext.current
    val shop = snapshot.shop
    var nameEn by remember(shop.id) { mutableStateOf(shop.name.en) }
    var nameTa by remember(shop.id) { mutableStateOf(shop.name.ta) }
    var areaEn by remember(shop.id) { mutableStateOf(shop.area.en) }
    var address by remember(shop.id) { mutableStateOf(shop.address) }
    var phone by remember(shop.id) { mutableStateOf(shop.phone) }
    var newStaff by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(Icons.Outlined.Storefront, contentDescription = null, tint = NeerColors.DeepCobalt)
            Text(
                text = stringResource(R.string.shop_settings_cta),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = NeerColors.TextPrimary
            )
        }

        // QR & Invite Code Card
        SolidSurfaceCard(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = stringResource(R.string.shop_qr_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = NeerColors.TextPrimary
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                DeterministicQrMatrix(
                    seed = shop.inviteLink,
                    modifier = Modifier.size(92.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = shop.code,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = NeerColors.DeepCobalt
                    )
                    Text(
                        text = shop.inviteLink,
                        style = MaterialTheme.typography.bodySmall,
                        color = NeerColors.TextSecondary
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = NeerColors.ActionBlueSoft,
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .clickable {
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(
                                        Intent.EXTRA_TEXT,
                                        "Order water cans from ${shop.name.en}: ${shop.inviteLink} (Code: ${shop.code})"
                                    )
                                }
                                runCatching {
                                    context.startActivity(Intent.createChooser(sendIntent, null))
                                }
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                Icons.Outlined.Share,
                                contentDescription = null,
                                tint = NeerColors.DeepCobalt,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = stringResource(R.string.share_invite_cta),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = NeerColors.DeepCobalt
                            )
                        }
                    }
                }
            }
        }

        // Staff Team Card
        SolidSurfaceCard(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = stringResource(R.string.staff_team_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = NeerColors.TextPrimary
            )
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                snapshot.staffMembers.forEach { member ->
                    StatusChip(
                        label = member,
                        containerColor = NeerColors.ActionBlueSoft,
                        contentColor = NeerColors.DeepCobalt
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = newStaff,
                    onValueChange = { newStaff = it },
                    label = { Text(stringResource(R.string.full_name_label)) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = NeerColors.DeepCobalt,
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            if (newStaff.isNotBlank()) {
                                onAddStaff(newStaff)
                                newStaff = ""
                            }
                        }
                ) {
                    Text(
                        text = stringResource(R.string.add_staff_cta),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp)
                    )
                }
            }
        }

        OutlinedTextField(
            value = nameEn,
            onValueChange = { nameEn = it },
            label = { Text(stringResource(R.string.field_shop_name_en)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = nameTa,
            onValueChange = { nameTa = it },
            label = { Text(stringResource(R.string.field_shop_name_ta)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = areaEn,
            onValueChange = { areaEn = it },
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
            value = phone,
            onValueChange = { phone = it },
            label = { Text(stringResource(R.string.phone_number_label)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        PrimaryPillButton(
            text = stringResource(R.string.action_continue),
            onClick = { onSaveShopDetails(nameEn, nameTa, areaEn, areaEn, address, phone) },
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(20.dp))
    }
}

@Composable
private fun DeterministicQrMatrix(
    seed: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = Color.White,
        border = BorderStroke(1.dp, NeerColors.CardStroke)
    ) {
        Canvas(modifier = Modifier.padding(6.dp)) {
            val grid = 11
            val cell = size.width / grid
            val hash = seed.hashCode()
            for (r in 0 until grid) {
                for (c in 0 until grid) {
                    val isFinderCorner = (r < 3 && c < 3) || (r < 3 && c >= grid - 3) || (r >= grid - 3 && c < 3)
                    val bit = ((hash ushr ((r * grid + c) % 31)) and 1) == 1
                    val filled = isFinderCorner || ((r + c + (if (bit) 1 else 0)) % 2 == 0)
                    if (filled) {
                        drawRect(
                            color = NeerColors.DeepCobalt,
                            topLeft = Offset(c * cell, r * cell),
                            size = Size(cell * 0.9f, cell * 0.9f)
                        )
                    }
                }
            }
        }
    }
}
