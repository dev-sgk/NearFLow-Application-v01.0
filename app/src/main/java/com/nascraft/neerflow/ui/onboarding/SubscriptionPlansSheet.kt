package com.nascraft.neerflow.ui.onboarding

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nascraft.neerflow.R
import com.nascraft.neerflow.data.model.SubscriptionPlanTier
import com.nascraft.neerflow.data.repository.ShopSnapshot
import com.nascraft.neerflow.ui.components.PrimaryPillButton
import com.nascraft.neerflow.ui.components.SolidSurfaceCard
import com.nascraft.neerflow.ui.components.StatusChip
import com.nascraft.neerflow.ui.components.formatInr
import com.nascraft.neerflow.ui.theme.NeerColors
import kotlin.math.roundToInt

@Composable
fun ReadOnlyGateBanner(
    onUpgradeClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = NeerColors.LemonVolt,
        border = BorderStroke(1.dp, NeerColors.DeepCobalt.copy(alpha = 0.25f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Outlined.Lock,
                contentDescription = null,
                tint = NeerColors.DeepCobalt,
                modifier = Modifier.size(24.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.read_only_banner_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = NeerColors.DeepCobalt
                )
                Text(
                    text = stringResource(R.string.read_only_banner_sub),
                    style = MaterialTheme.typography.bodySmall,
                    color = NeerColors.DeepCobalt.copy(alpha = 0.85f)
                )
            }
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = NeerColors.DeepCobalt,
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .clickable(onClick = onUpgradeClick)
            ) {
                Text(
                    text = stringResource(R.string.upgrade_now_cta),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }
    }
}

@Composable
fun PlansAndRazorpaySheetContent(
    snapshot: ShopSnapshot,
    onUpgradeComplete: (planId: String, isAnnual: Boolean) -> Unit
) {
    val lang = snapshot.language
    var isAnnual by remember { mutableStateOf(false) }
    var checkoutTier by remember { mutableStateOf<SubscriptionPlanTier?>(null) }
    var paymentChannel by remember { mutableStateOf("UPI") }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        val currentCheckout = checkoutTier
        if (currentCheckout == null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.plans_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = NeerColors.TextPrimary
                )
                StatusChip(
                    label = stringResource(R.string.early_bird_badge),
                    containerColor = NeerColors.LemonVolt,
                    contentColor = NeerColors.DeepCobalt
                )
            }

            // Monthly vs Annual (2 months free) toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BillingCycleChip(
                    label = stringResource(R.string.billing_monthly_label),
                    selected = !isAnnual,
                    onClick = { isAnnual = false },
                    modifier = Modifier.weight(1f)
                )
                BillingCycleChip(
                    label = stringResource(R.string.billing_annual_label),
                    selected = isAnnual,
                    onClick = { isAnnual = true },
                    modifier = Modifier.weight(1f)
                )
            }

            snapshot.subscriptionPlans.forEach { tier ->
                val price = if (isAnnual) tier.annualPriceInr else tier.monthlyPriceInr
                val suffix = stringResource(if (isAnnual) R.string.per_year_suffix else R.string.per_month_suffix)

                SolidSurfaceCard(
                    border = BorderStroke(
                        width = if (tier.isPopular) 2.dp else 1.dp,
                        color = if (tier.isPopular) NeerColors.DeepCobalt else NeerColors.CardStroke
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = tier.name.resolve(lang),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = NeerColors.DeepCobalt
                        )
                        if (tier.isPopular) {
                            StatusChip(
                                label = stringResource(R.string.popular_badge),
                                containerColor = NeerColors.LemonVolt,
                                contentColor = NeerColors.DeepCobalt
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "${formatInr(price)}$suffix",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = NeerColors.TextPrimary
                    )
                    Text(
                        text = "${tier.customerLimitLabel.resolve(lang)} • ${tier.staffLimitLabel.resolve(lang)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = NeerColors.TextSecondary
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    tier.highlights.forEach { hl ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                Icons.Outlined.CheckCircle,
                                contentDescription = null,
                                tint = NeerColors.RoyalCobalt,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = hl.resolve(lang),
                                style = MaterialTheme.typography.bodySmall,
                                color = NeerColors.TextPrimary
                            )
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    PrimaryPillButton(
                        text = stringResource(R.string.choose_plan_cta, tier.name.resolve(lang)),
                        onClick = { checkoutTier = tier },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        } else {
            // Mock Razorpay Subscription Checkout with 18% GST Invoice Breakdown (SB-6)
            val subtotal = if (isAnnual) currentCheckout.annualPriceInr else currentCheckout.monthlyPriceInr
            val gst = (subtotal * 0.18).roundToInt()
            val totalPayable = subtotal + gst

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                IconButton(onClick = { checkoutTier = null }) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = null)
                }
                Text(
                    text = stringResource(R.string.razorpay_mock_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = NeerColors.TextPrimary
                )
            }

            SolidSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "${currentCheckout.name.resolve(lang)} (${if (isAnnual) stringResource(R.string.billing_annual_label) else stringResource(R.string.billing_monthly_label)})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = NeerColors.DeepCobalt
                )
                Spacer(modifier = Modifier.height(10.dp))
                InvoiceLine(stringResource(R.string.plan_subtotal_label), formatInr(subtotal), false)
                Spacer(modifier = Modifier.height(4.dp))
                InvoiceLine(stringResource(R.string.gst_18_label), formatInr(gst), false)
                Spacer(modifier = Modifier.height(8.dp))
                InvoiceLine(stringResource(R.string.total_payable_label), formatInr(totalPayable), true)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("UPI", "Card", "Netbanking").forEach { channel ->
                    BillingCycleChip(
                        label = channel,
                        selected = paymentChannel == channel,
                        onClick = { paymentChannel = channel },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            PrimaryPillButton(
                text = stringResource(R.string.pay_now_mock_cta),
                leadingIcon = Icons.Outlined.Verified,
                onClick = {
                    onUpgradeComplete(currentCheckout.id, isAnnual)
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
        Spacer(modifier = Modifier.height(18.dp))
    }
}

@Composable
private fun BillingCycleChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) NeerColors.DeepCobalt else NeerColors.SurfaceWhite,
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) NeerColors.DeepCobalt else NeerColors.CardStroke
        ),
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) Color.White else NeerColors.TextPrimary
            )
        }
    }
}

@Composable
private fun InvoiceLine(label: String, value: String, highlight: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = if (highlight) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium,
            fontWeight = if (highlight) FontWeight.Bold else FontWeight.Normal,
            color = NeerColors.TextPrimary
        )
        Text(
            text = value,
            style = if (highlight) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold,
            color = if (highlight) NeerColors.DeepCobalt else NeerColors.TextPrimary
        )
    }
}
