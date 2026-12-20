package com.nascraft.neerflow.ui.customer

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nascraft.neerflow.R
import com.nascraft.neerflow.data.model.AppLanguage
import com.nascraft.neerflow.data.model.LedgerEntryType
import com.nascraft.neerflow.data.repository.ShopSnapshot
import com.nascraft.neerflow.ui.components.LanguageTogglePill
import com.nascraft.neerflow.ui.components.PrimaryPillButton
import com.nascraft.neerflow.ui.components.SolidSurfaceCard
import com.nascraft.neerflow.ui.components.StatusChip
import com.nascraft.neerflow.ui.components.formatInr
import com.nascraft.neerflow.ui.theme.NeerColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomerProfileScreen(
    snapshot: ShopSnapshot,
    onLanguageChange: (AppLanguage) -> Unit,
    onUpdateProfile: (name: String, phone: String, address: String, verified: Boolean?) -> Unit,
    onToggleNotifications: (Boolean) -> Unit,
    onConnectShopCode: (String) -> Unit,
    onOpenWorkspaceSettings: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenAuthSheet: (() -> Unit)? = null,
    onSendOtp: ((phone: String, onDone: (Boolean) -> Unit) -> Unit)? = null,
    onVerifyOtp: ((phone: String, otp: String, onDone: (Boolean) -> Unit) -> Unit)? = null,
    onLogout: (() -> Unit)? = null
) {
    val lang = snapshot.language
    val customer = snapshot.customers.first { it.id == snapshot.activeCustomerId }
    val ledger = snapshot.ledgerEntries.filter { it.customerId == customer.id }
    val depositTotal = customer.emptyCansHeld * customer.depositPerCanInr

    var showOtpSheet by remember { mutableStateOf(false) }
    var showJoinShopSheet by remember { mutableStateOf(false) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Customer Profile & Verified Phone / Shop Card
        SolidSurfaceCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(NeerColors.HeroHeaderGradient),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Person,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = customer.name.ifBlank { stringResource(R.string.profile_guest_name) },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = NeerColors.TextPrimary
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = if (customer.isPhoneVerified) customer.phone
                            else stringResource(R.string.guest_profile_banner_sub),
                            style = MaterialTheme.typography.bodyMedium,
                            color = NeerColors.TextSecondary
                        )
                        if (customer.isPhoneVerified) {
                            Icon(
                                imageVector = Icons.Outlined.Verified,
                                contentDescription = stringResource(R.string.profile_phone_verified),
                                tint = NeerColors.RoyalCobalt,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    if (customer.address.isNotBlank()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = customer.address,
                            style = MaterialTheme.typography.labelMedium,
                            color = NeerColors.TextTertiary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = NeerColors.ActionBlueSoft,
                    border = BorderStroke(1.dp, NeerColors.RoyalCobalt),
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            if (!customer.isPhoneVerified && onOpenAuthSheet != null) {
                                onOpenAuthSheet()
                            } else {
                                showOtpSheet = true
                            }
                        }
                ) {
                    Text(
                        text = stringResource(
                            if (customer.isPhoneVerified) R.string.edit_profile_cta
                            else R.string.login_signup_cta
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = NeerColors.RoyalCobalt,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    )
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = NeerColors.NeutralSlateSoft,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { showJoinShopSheet = true }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.QrCode2,
                            contentDescription = null,
                            tint = NeerColors.DeepCobalt,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.join_shop_cta),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = NeerColors.DeepCobalt
                        )
                    }
                }
            }
        }

        // 2. Empty Can Balance Card (CA-9)
        SolidSurfaceCard(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = stringResource(R.string.empty_can_balance_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = NeerColors.TextPrimary
            )
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CanMetricColumn(
                    value = "${customer.emptyCansHeld}",
                    label = stringResource(R.string.cans_with_me_label),
                    color = NeerColors.DeepCobalt,
                    modifier = Modifier.weight(1f)
                )
                VerticalDivider(modifier = Modifier.height(28.dp), color = NeerColors.CardStroke)
                CanMetricColumn(
                    value = "${customer.emptyCansReturnedTotal}",
                    label = stringResource(R.string.cans_returned_label),
                    color = NeerColors.RoyalCobalt,
                    modifier = Modifier.weight(1f)
                )
                VerticalDivider(modifier = Modifier.height(28.dp), color = NeerColors.CardStroke)
                CanMetricColumn(
                    value = formatInr(depositTotal),
                    label = stringResource(R.string.deposit_held_label),
                    color = NeerColors.SkyCornflower,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // 3. Ledger & Bills Card (CA-8)
        SolidSurfaceCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.ledger_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = NeerColors.TextPrimary
                )
                StatusChip(
                    label = formatInr(customer.outstandingBalanceInr),
                    containerColor = NeerColors.LemonVolt,
                    contentColor = NeerColors.DeepCobalt
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (ledger.isEmpty()) {
                Text(
                    text = "${stringResource(R.string.no_ledger_title)} • ${stringResource(R.string.no_ledger_subtitle)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = NeerColors.TextSecondary
                )
            } else {
                ledger.take(8).forEachIndexed { idx, entry ->
                    if (idx > 0) {
                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 8.dp),
                            color = NeerColors.CardStroke
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = entry.description.resolve(lang),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = NeerColors.TextPrimary
                            )
                            Text(
                                text = entry.dateLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = NeerColors.TextTertiary
                            )
                        }
                        val isPayment = entry.type == LedgerEntryType.PAYMENT
                        Text(
                            text = if (isPayment) "-${formatInr(-entry.amountInr)}" else "+${formatInr(entry.amountInr)}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (isPayment) NeerColors.RoyalCobalt else NeerColors.DeepCobalt
                        )
                    }
                }
            }
        }

        // 4. Language, Notifications & Workspace Role Settings
        SolidSurfaceCard(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.choose_language_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = NeerColors.TextPrimary,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = NeerColors.DeepCobalt
                ) {
                    Box(modifier = Modifier.padding(3.dp)) {
                        LanguageTogglePill(
                            currentLanguage = lang,
                            onSelectLanguage = onLanguageChange
                        )
                    }
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp), color = NeerColors.CardStroke)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.NotificationsActive,
                        contentDescription = null,
                        tint = NeerColors.RoyalCobalt,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = stringResource(R.string.notifications_pref_title),
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = NeerColors.TextPrimary
                        )
                        Text(
                            text = stringResource(R.string.notifications_pref_sub),
                            style = MaterialTheme.typography.labelMedium,
                            color = NeerColors.TextSecondary
                        )
                    }
                }
                Switch(
                    checked = customer.notificationsEnabled,
                    onCheckedChange = onToggleNotifications,
                    colors = SwitchDefaults.colors(checkedTrackColor = NeerColors.RoyalCobalt)
                )
            }

            Spacer(modifier = Modifier.height(14.dp))
            PrimaryPillButton(
                text = stringResource(R.string.switch_role_cta),
                onClick = onOpenWorkspaceSettings,
                modifier = Modifier.fillMaxWidth()
            )
            if (customer.isPhoneVerified && onLogout != null) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = NeerColors.ActionBlueSoft,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(999.dp))
                        .clickable(onClick = onLogout)
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 12.dp)) {
                        Text(
                            text = stringResource(R.string.logout_cta),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = NeerColors.DeepCobalt
                        )
                    }
                }
            }
        }
    }

    if (showOtpSheet) {
        ModalBottomSheet(
            onDismissRequest = { showOtpSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = NeerColors.SurfaceWhite
        ) {
            var name by remember { mutableStateOf(customer.name) }
            var phone by remember { mutableStateOf(customer.phone) }
            var address by remember { mutableStateOf(customer.address) }
            var otpSent by remember { mutableStateOf(false) }
            var otpCode by remember { mutableStateOf("") }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
            ) {
                Text(
                    text = stringResource(R.string.otp_sheet_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = NeerColors.TextPrimary
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.full_name_label)) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = NeerColors.RoyalCobalt,
                        unfocusedBorderColor = NeerColors.CardStroke
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text(stringResource(R.string.phone_number_label)) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = NeerColors.RoyalCobalt,
                        unfocusedBorderColor = NeerColors.CardStroke
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it },
                    label = { Text(stringResource(R.string.delivery_address_label)) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = NeerColors.RoyalCobalt,
                        unfocusedBorderColor = NeerColors.CardStroke
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                if (otpSent) {
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = otpCode,
                        onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) otpCode = it },
                        label = { Text(stringResource(R.string.enter_otp_label)) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = NeerColors.RoyalCobalt,
                            unfocusedBorderColor = NeerColors.CardStroke
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
                PrimaryPillButton(
                    text = stringResource(
                        if (!otpSent) R.string.send_otp_cta else R.string.verify_save_cta
                    ),
                    onClick = {
                        if (!otpSent) {
                            if (onSendOtp != null && phone.isNotBlank()) {
                                onSendOtp(phone) { sentOk ->
                                    if (sentOk) {
                                        otpSent = true
                                    }
                                }
                            }
                        } else {
                            if (onVerifyOtp != null && phone.isNotBlank() && otpCode.length == 6) {
                                onVerifyOtp(phone, otpCode) { verifiedRemote ->
                                    if (verifiedRemote) {
                                        onUpdateProfile(name, phone, address, true)
                                        showOtpSheet = false
                                    }
                                }
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }

    if (showJoinShopSheet) {
        ModalBottomSheet(
            onDismissRequest = { showJoinShopSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = NeerColors.SurfaceWhite
        ) {
            var code by remember { mutableStateOf("") }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
            ) {
                Text(
                    text = stringResource(R.string.join_shop_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = NeerColors.TextPrimary
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it },
                    placeholder = { Text(stringResource(R.string.shop_code_hint)) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = NeerColors.RoyalCobalt,
                        unfocusedBorderColor = NeerColors.CardStroke
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(16.dp))
                PrimaryPillButton(
                    text = stringResource(R.string.connect_cta),
                    enabled = code.isNotBlank(),
                    onClick = {
                        onConnectShopCode(code)
                        showJoinShopSheet = false
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }
}

@Composable
private fun CanMetricColumn(
    value: String,
    label: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = color
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = NeerColors.TextSecondary
        )
    }
}
