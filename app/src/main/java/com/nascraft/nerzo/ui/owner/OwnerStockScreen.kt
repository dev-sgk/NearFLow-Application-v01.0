package com.nascraft.nerzo.ui.owner

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.nascraft.nerzo.R
import com.nascraft.nerzo.data.model.BilingualText
import com.nascraft.nerzo.data.model.CategoryArtType
import com.nascraft.nerzo.data.model.Product
import com.nascraft.nerzo.data.repository.ShopSnapshot
import com.nascraft.nerzo.ui.components.NeerFilterChipPill
import com.nascraft.nerzo.ui.components.NeerSegmentPill
import com.nascraft.nerzo.ui.components.PrimaryPillButton
import com.nascraft.nerzo.ui.components.ProductPhotoArt
import com.nascraft.nerzo.ui.components.SolidSurfaceCard
import com.nascraft.nerzo.ui.components.StatusChip
import com.nascraft.nerzo.ui.components.formatInr
import com.nascraft.nerzo.ui.theme.NeerColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OwnerStockScreen(
    snapshot: ShopSnapshot,
    onSaveProduct: (
        productId: String?,
        categoryId: String,
        nameEn: String,
        nameTa: String,
        unitEn: String,
        unitTa: String,
        priceInr: Int,
        stockCount: Int,
        reorderLevel: Int,
        isAvailable: Boolean
    ) -> Unit,
    onAddBatch: (productId: String, batchCode: String, quantity: Int, expiryDateLabel: String, daysToExpiry: Int) -> Unit,
    onAdjustConsumable: (consumableId: String, delta: Int) -> Unit,
    onAddExpense: (categoryEn: String, categoryTa: String, amountInr: Int, note: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val lang = snapshot.language
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Products, 1 = Batches & Consumables, 2 = Expenses
    var editingProduct by remember { mutableStateOf<Product?>(null) }
    var showNewProductSheet by remember { mutableStateOf(false) }
    var showAddBatchSheet by remember { mutableStateOf(false) }
    var showAddExpenseSheet by remember { mutableStateOf(false) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            NeerSegmentPill(
                label = stringResource(R.string.stock_products_tab),
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                modifier = Modifier.weight(1f)
            )
            NeerSegmentPill(
                label = stringResource(R.string.stock_batches_tab),
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                modifier = Modifier.weight(1f)
            )
            NeerSegmentPill(
                label = stringResource(R.string.stock_expenses_tab),
                selected = selectedTab == 2,
                onClick = { selectedTab = 2 },
                modifier = Modifier.weight(1f)
            )
        }

        when (selectedTab) {
            0 -> {
                PrimaryPillButton(
                    text = stringResource(R.string.add_product_cta),
                    onClick = { showNewProductSheet = true },
                    modifier = Modifier.fillMaxWidth()
                )

                snapshot.products.forEach { product ->
                    val artType = snapshot.categories
                        .firstOrNull { it.id == product.categoryId }
                        ?.artType ?: CategoryArtType.OTHERS

                    SolidSurfaceCard(
                        onClick = { editingProduct = product },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            ProductPhotoArt(
                                productId = product.id,
                                fallbackCategory = artType,
                                modifier = Modifier.size(56.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = product.name.resolve(lang),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = NeerColors.TextPrimary
                                )
                                Text(
                                    text = "${product.unit.resolve(lang)} • ${formatInr(product.priceInr)} • ${stringResource(R.string.stock_count_format, product.stockCount)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = NeerColors.TextSecondary
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (product.isLowStock) {
                                        StatusChip(
                                            label = stringResource(R.string.low_stock_chip),
                                            containerColor = NeerColors.LemonVolt,
                                            contentColor = NeerColors.DeepCobalt
                                        )
                                    }
                                    product.nearestExpiryDays?.takeIf { it <= 14 }?.let { days ->
                                        StatusChip(
                                            label = stringResource(R.string.expiring_soon_chip, days),
                                            containerColor = NeerColors.ActionBlueSoft,
                                            contentColor = NeerColors.DeepCobalt
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            1 -> {
                PrimaryPillButton(
                    text = stringResource(R.string.add_batch_cta),
                    onClick = { showAddBatchSheet = true },
                    modifier = Modifier.fillMaxWidth()
                )

                if (snapshot.batches.isEmpty()) {
                    SolidSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = stringResource(R.string.state_empty_title),
                            style = MaterialTheme.typography.bodyMedium,
                            color = NeerColors.TextSecondary
                        )
                    }
                } else {
                    snapshot.batches.forEach { batch ->
                        val prodName = snapshot.products
                            .firstOrNull { it.id == batch.productId }
                            ?.name?.resolve(lang) ?: batch.productId
                        SolidSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "$prodName • ${batch.batchCode}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = NeerColors.TextPrimary
                                    )
                                    Text(
                                        text = stringResource(R.string.qty_exp_format, batch.quantity, batch.expiryDateLabel),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = NeerColors.TextSecondary
                                    )
                                }
                                StatusChip(
                                    label = stringResource(R.string.stock_short_days, batch.daysToExpiry),
                                    containerColor = if (batch.daysToExpiry <= 14) NeerColors.LemonVolt else NeerColors.ActionBlueSoft,
                                    contentColor = NeerColors.DeepCobalt
                                )
                            }
                        }
                    }
                }

                if (snapshot.consumables.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.consumables_label),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = NeerColors.TextSecondary,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                    snapshot.consumables.forEach { item ->
                        SolidSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.name.resolve(lang),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "${item.quantity} ${item.unitLabel.resolve(lang)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = NeerColors.TextSecondary
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    SmallCircleIconButton(Icons.Outlined.Remove) {
                                        onAdjustConsumable(item.id, -25)
                                    }
                                    SmallCircleIconButton(Icons.Outlined.Add) {
                                        onAdjustConsumable(item.id, 50)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            else -> {
                PrimaryPillButton(
                    text = stringResource(R.string.add_expense_cta),
                    onClick = { showAddExpenseSheet = true },
                    modifier = Modifier.fillMaxWidth()
                )

                val totalExp = snapshot.expenses.sumOf { it.amountInr }
                SolidSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            text = stringResource(R.string.expenses_total_label),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = formatInr(totalExp),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = NeerColors.DeepCobalt
                        )
                    }
                }

                snapshot.expenses.forEach { exp ->
                    SolidSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = exp.category.resolve(lang),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${exp.dateLabel} • ${exp.note}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = NeerColors.TextSecondary
                                )
                            }
                            Text(
                                text = formatInr(exp.amountInr),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = NeerColors.RoyalCobalt
                            )
                        }
                    }
                }
            }
        }
    }

    if (showNewProductSheet || editingProduct != null) {
        ModalBottomSheet(
            onDismissRequest = {
                showNewProductSheet = false
                editingProduct = null
            },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = NeerColors.SurfaceWhite
        ) {
            ProductEditorSheetContent(
                snapshot = snapshot,
                existing = editingProduct,
                onSave = { catId, nameEn, nameTa, unitEn, unitTa, price, stock, reorder, available ->
                    onSaveProduct(editingProduct?.id, catId, nameEn, nameTa, unitEn, unitTa, price, stock, reorder, available)
                    showNewProductSheet = false
                    editingProduct = null
                }
            )
        }
    }

    if (showAddBatchSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAddBatchSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = NeerColors.SurfaceWhite
        ) {
            AddBatchSheetContent(
                snapshot = snapshot,
                onSave = { prodId, code, qty, expLabel, days ->
                    onAddBatch(prodId, code, qty, expLabel, days)
                    showAddBatchSheet = false
                }
            )
        }
    }

    if (showAddExpenseSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAddExpenseSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = NeerColors.SurfaceWhite
        ) {
            AddExpenseSheetContent(
                onSave = { catEn, amt, note ->
                    onAddExpense(catEn, catEn, amt, note)
                    showAddExpenseSheet = false
                }
            )
        }
    }
}

@Composable
private fun SmallCircleIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit
) {
    Surface(
        shape = CircleShape,
        color = NeerColors.ActionBlueSoft,
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = NeerColors.DeepCobalt, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun ProductEditorSheetContent(
    snapshot: ShopSnapshot,
    existing: Product?,
    onSave: (String, String, String, String, String, Int, Int, Int, Boolean) -> Unit
) {
    val lang = snapshot.language
    val fallbackCategories = remember {
        listOf(
            "cat_water" to BilingualText("Water Cans", "தண்ணீர் கேன்"),
            "cat_rice" to BilingualText("Rice", "அரிசி"),
            "cat_dal" to BilingualText("Dal & Pulses", "பருப்பு"),
            "cat_others" to BilingualText("Essentials", "அத்தியாவசியம்")
        )
    }
    var categoryId by remember {
        mutableStateOf(
            existing?.categoryId
                ?: snapshot.categories.firstOrNull()?.id
                ?: fallbackCategories.first().first
        )
    }
    var nameEn by remember { mutableStateOf(existing?.name?.en ?: "") }
    var nameTa by remember { mutableStateOf(existing?.name?.ta ?: "") }
    var unitEn by remember { mutableStateOf(existing?.unit?.en ?: "20L Can") }
    var unitTa by remember { mutableStateOf(existing?.unit?.ta ?: "20லி கேன்") }
    var priceText by remember { mutableStateOf((existing?.priceInr ?: 40).toString()) }
    var stockText by remember { mutableStateOf((existing?.stockCount ?: 50).toString()) }
    var reorderText by remember { mutableStateOf((existing?.reorderLevel ?: 15).toString()) }
    var available by remember { mutableStateOf(existing?.isAvailable ?: true) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = if (existing == null) stringResource(R.string.add_product_cta) else existing.name.resolve(lang),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (snapshot.categories.isNotEmpty()) {
                snapshot.categories.forEach { cat ->
                    NeerFilterChipPill(cat.name.resolve(lang), categoryId == cat.id, { categoryId = cat.id })
                }
            } else {
                fallbackCategories.forEach { (id, label) ->
                    NeerFilterChipPill(label.resolve(lang), categoryId == id, { categoryId = id })
                }
            }
        }
        OutlinedTextField(value = nameEn, onValueChange = { nameEn = it }, label = { Text(stringResource(R.string.field_name_en)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = nameTa, onValueChange = { nameTa = it }, label = { Text(stringResource(R.string.field_name_ta)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = unitEn, onValueChange = { unitEn = it }, label = { Text(stringResource(R.string.field_unit_en)) }, singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField(value = unitTa, onValueChange = { unitTa = it }, label = { Text(stringResource(R.string.field_unit_ta)) }, singleLine = true, modifier = Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = priceText,
                onValueChange = { s -> priceText = s.filter { it.isDigit() } },
                label = { Text(stringResource(R.string.field_price_inr)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = stockText,
                onValueChange = { s -> stockText = s.filter { it.isDigit() } },
                label = { Text(stringResource(R.string.field_stock)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = reorderText,
                onValueChange = { s -> reorderText = s.filter { it.isDigit() } },
                label = { Text(stringResource(R.string.field_min_stock)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.in_stock_label), style = MaterialTheme.typography.titleSmall)
            Switch(
                checked = available,
                onCheckedChange = { available = it },
                colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = NeerColors.DeepCobalt)
            )
        }
        PrimaryPillButton(
            text = stringResource(R.string.action_continue),
            enabled = nameEn.isNotBlank(),
            onClick = {
                onSave(
                    categoryId,
                    nameEn,
                    nameTa,
                    unitEn,
                    unitTa,
                    priceText.toIntOrNull() ?: 40,
                    stockText.toIntOrNull() ?: 0,
                    reorderText.toIntOrNull() ?: 10,
                    available
                )
            },
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun AddBatchSheetContent(
    snapshot: ShopSnapshot,
    onSave: (String, String, Int, String, Int) -> Unit
) {
    val lang = snapshot.language
    var selectedProductId by remember { mutableStateOf(snapshot.products.firstOrNull()?.id.orEmpty()) }
    var batchCode by remember { mutableStateOf("RO-NEW-01") }
    var qtyText by remember { mutableStateOf("50") }
    var expiryLabel by remember { mutableStateOf("31 Dec 2026") }
    var daysText by remember { mutableStateOf("30") }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = stringResource(R.string.add_batch_cta),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )
        if (snapshot.products.isEmpty()) {
            Text(
                text = "Add a product first before creating a stock batch.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                snapshot.products.forEach { prod ->
                    NeerFilterChipPill(prod.name.resolve(lang), selectedProductId == prod.id, {
                        selectedProductId = prod.id
                    })
                }
            }
        }
        OutlinedTextField(value = batchCode, onValueChange = { batchCode = it }, label = { Text(stringResource(R.string.field_batch_code)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = qtyText,
                onValueChange = { s -> qtyText = s.filter { it.isDigit() } },
                label = { Text(stringResource(R.string.quantity_label)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = daysText,
                onValueChange = { s -> daysText = s.filter { it.isDigit() } },
                label = { Text(stringResource(R.string.field_days_to_expiry)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
        }
        OutlinedTextField(value = expiryLabel, onValueChange = { expiryLabel = it }, label = { Text(stringResource(R.string.field_expiry_date)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        PrimaryPillButton(
            text = stringResource(R.string.action_continue),
            enabled = selectedProductId.isNotBlank(),
            onClick = {
                onSave(
                    selectedProductId,
                    batchCode,
                    qtyText.toIntOrNull() ?: 10,
                    expiryLabel,
                    daysText.toIntOrNull() ?: 30
                )
            },
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun AddExpenseSheetContent(
    onSave: (String, Int, String) -> Unit
) {
    var category by remember { mutableStateOf("Delivery Fuel") }
    var amountText by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = stringResource(R.string.add_expense_cta),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )
        OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text(stringResource(R.string.field_category)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(
            value = amountText,
            onValueChange = { s -> amountText = s.filter { it.isDigit() } },
            label = { Text(stringResource(R.string.amount_inr_label)) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text(stringResource(R.string.field_note)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        PrimaryPillButton(
            text = stringResource(R.string.action_continue),
            enabled = category.isNotBlank() && (amountText.toIntOrNull() ?: 0) > 0,
            onClick = { onSave(category, amountText.toIntOrNull() ?: 0, note) },
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(16.dp))
    }
}
