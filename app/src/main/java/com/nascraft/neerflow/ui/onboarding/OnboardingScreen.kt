package com.nascraft.neerflow.ui.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.CheckBoxOutlineBlank
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.RocketLaunch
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
import com.nascraft.neerflow.R
import com.nascraft.neerflow.data.repository.ShopSnapshot
import com.nascraft.neerflow.ui.components.PrimaryPillButton
import com.nascraft.neerflow.ui.components.SolidSurfaceCard
import com.nascraft.neerflow.ui.components.StatusChip
import com.nascraft.neerflow.ui.theme.NeerColors

/**
 * Merged Owner Setup Wizard, Launch Checklist, and Subscription Plan upgrade drawer.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OwnerSetupSheetContent(
    snapshot: ShopSnapshot,
    onSignUpOwner: (String) -> Unit,
    onSaveShopWizard: (nameEn: String, nameTa: String, areasCsv: String, address: String, phone: String) -> Unit,
    onToggleChecklistStep: (String) -> Unit,
    onUpgradeSubscription: (planId: String, isAnnual: Boolean) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier
) {
    val lang = snapshot.language
    val isReadOnly = snapshot.shop.isReadOnly
    var showPlansSheet by remember { mutableStateOf(false) }

    var email by remember(snapshot.ownerEmail) { mutableStateOf(snapshot.ownerEmail) }
    var wizardStep by remember { mutableIntStateOf(1) }
    var shopNameEn by remember(snapshot.shop.name.en) { mutableStateOf(snapshot.shop.name.en) }
    var shopNameTa by remember(snapshot.shop.name.ta) { mutableStateOf(snapshot.shop.name.ta) }
    var areasCsv by remember(snapshot.deliveryAreas) {
        mutableStateOf(
            if (snapshot.deliveryAreas.isNotEmpty()) snapshot.deliveryAreas.joinToString(", ")
            else snapshot.shop.area.en
        )
    }
    var address by remember(snapshot.shop.address) { mutableStateOf(snapshot.shop.address) }
    var phone by remember(snapshot.shop.phone) { mutableStateOf(snapshot.shop.phone) }

    val completedCount = snapshot.onboardingSteps.count { it.isDone }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (isReadOnly) {
            ReadOnlyGateBanner(onUpgradeClick = { showPlansSheet = true })
        }

        // Trial Hero & Plan Card
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = Color.Transparent
        ) {
            Column(
                modifier = Modifier
                    .background(NeerColors.HeroHeaderGradient)
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = snapshot.shop.subscriptionPlanName,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    StatusChip(
                        label = stringResource(
                            R.string.trial_banner_label,
                            snapshot.shop.subscriptionPlanName,
                            snapshot.shop.trialDaysRemaining
                        ),
                        containerColor = NeerColors.LemonVolt,
                        contentColor = NeerColors.DeepCobalt
                    )
                }

                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = NeerColors.LemonVolt,
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .clickable { showPlansSheet = true }
                ) {
                    Text(
                        text = stringResource(R.string.upgrade_now_cta),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = NeerColors.DeepCobalt,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                    )
                }
            }
        }

        // Owner Email Signup
        SolidSurfaceCard(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = stringResource(R.string.owner_signup_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = NeerColors.TextPrimary
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = if (snapshot.isOwnerSignedUp) {
                    stringResource(R.string.signed_in_as_label, snapshot.ownerEmail)
                } else {
                    stringResource(R.string.owner_signup_subtitle)
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (snapshot.isOwnerSignedUp) NeerColors.RoyalCobalt else NeerColors.TextSecondary
            )
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
                value = email,
                onValueChange = { email = it },
                enabled = !isReadOnly,
                label = { Text(stringResource(R.string.owner_email_label)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(10.dp))
            PrimaryPillButton(
                text = stringResource(R.string.create_owner_account_cta),
                enabled = !isReadOnly && email.contains("@"),
                leadingIcon = Icons.Outlined.CheckCircle,
                onClick = { onSignUpOwner(email) },
                modifier = Modifier.fillMaxWidth()
            )
        }

        // Guided Shop Setup Wizard
        SolidSurfaceCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.setup_wizard_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = NeerColors.TextPrimary
                )
                StatusChip(
                    label = stringResource(R.string.setup_wizard_step_label, wizardStep),
                    containerColor = NeerColors.ActionBlueSoft,
                    contentColor = NeerColors.DeepCobalt
                )
            }
            Spacer(modifier = Modifier.height(10.dp))

            when (wizardStep) {
                1 -> {
                    OutlinedTextField(
                        value = shopNameEn,
                        onValueChange = { shopNameEn = it },
                        enabled = !isReadOnly,
                        label = { Text(stringResource(R.string.field_shop_name_en)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = shopNameTa,
                        onValueChange = { shopNameTa = it },
                        enabled = !isReadOnly,
                        label = { Text(stringResource(R.string.field_shop_name_ta)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                2 -> {
                    OutlinedTextField(
                        value = areasCsv,
                        onValueChange = { areasCsv = it },
                        enabled = !isReadOnly,
                        label = { Text(stringResource(R.string.delivery_areas_label)) },
                        placeholder = { Text(stringResource(R.string.delivery_areas_hint)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = address,
                        onValueChange = { address = it },
                        enabled = !isReadOnly,
                        label = { Text(stringResource(R.string.delivery_address_label)) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = phone,
                        onValueChange = { phone = it },
                        enabled = !isReadOnly,
                        label = { Text(stringResource(R.string.phone_number_label)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                else -> {
                    Text(
                        text = stringResource(R.string.products_ready_label, snapshot.products.size),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = NeerColors.RoyalCobalt
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "${snapshot.shop.name.resolve(lang)} • ${snapshot.shop.code}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = NeerColors.TextPrimary
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (wizardStep > 1) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = NeerColors.ActionBlueSoft,
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .clickable { wizardStep-- }
                    ) {
                        Text(
                            text = stringResource(R.string.back_cta),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = NeerColors.DeepCobalt,
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)
                        )
                    }
                }

                if (wizardStep < 3) {
                    PrimaryPillButton(
                        text = stringResource(R.string.save_shop_wizard_cta),
                        enabled = !isReadOnly,
                        onClick = {
                            onSaveShopWizard(shopNameEn, shopNameTa, areasCsv, address, phone)
                            wizardStep++
                        },
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    PrimaryPillButton(
                        text = stringResource(R.string.done_cta),
                        leadingIcon = Icons.Outlined.RocketLaunch,
                        onClick = onDone,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Launch Checklist
        SolidSurfaceCard(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = stringResource(
                    R.string.onboarding_checklist_title,
                    completedCount,
                    snapshot.onboardingSteps.size
                ),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = NeerColors.TextPrimary
            )
            Spacer(modifier = Modifier.height(8.dp))
            snapshot.onboardingSteps.forEach { step ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(enabled = !isReadOnly) { onToggleChecklistStep(step.id) }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = if (step.isDone) Icons.Outlined.CheckBox else Icons.Outlined.CheckBoxOutlineBlank,
                        contentDescription = null,
                        tint = if (step.isDone) NeerColors.DeepCobalt else NeerColors.TextSecondary
                    )
                    Text(
                        text = step.title.resolve(lang),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (step.isDone) NeerColors.RoyalCobalt else NeerColors.TextPrimary,
                        fontWeight = if (step.isDone) FontWeight.SemiBold else FontWeight.Normal
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
    }

    if (showPlansSheet) {
        ModalBottomSheet(
            onDismissRequest = { showPlansSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = NeerColors.SurfaceWhite
        ) {
            PlansAndRazorpaySheetContent(
                snapshot = snapshot,
                onUpgradeComplete = { planId, isAnnual ->
                    onUpgradeSubscription(planId, isAnnual)
                    showPlansSheet = false
                }
            )
        }
    }
}
