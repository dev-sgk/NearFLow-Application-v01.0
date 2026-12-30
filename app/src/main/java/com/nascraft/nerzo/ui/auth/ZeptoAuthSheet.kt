package com.nascraft.nerzo.ui.auth

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.Icon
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.nascraft.nerzo.R
import com.nascraft.nerzo.data.model.UserRole
import com.nascraft.nerzo.data.repository.ShopSnapshot
import com.nascraft.nerzo.ui.theme.NeerColors

/**
 * Zepto-inspired dual Login / Sign Up drawer for both Customer and Shop Owner.
 */
@Composable
fun ZeptoAuthSheetContent(
    snapshot: ShopSnapshot,
    initialRole: UserRole = UserRole.CUSTOMER,
    initialSignUp: Boolean = false,
    onSendOtp: (phone: String, shopCode: String, onDone: (ok: Boolean, devOtp: String?, error: String?) -> Unit) -> Unit,
    onVerifyOtp: (phone: String, otp: String, shopCode: String, role: UserRole, onDone: (ok: Boolean, error: String?) -> Unit) -> Unit,
    onCustomerAuthSuccess: (name: String, phone: String, address: String, shopCode: String) -> Unit,
    onOwnerAuthSuccess: (email: String, phone: String, shopName: String, area: String, shopCode: String) -> Unit
) {
    val customer = snapshot.customers.first { it.id == snapshot.activeCustomerId }
    var selectedRole by remember(initialRole) { mutableStateOf(initialRole) }
    var isSignUp by remember(initialSignUp) { mutableStateOf(initialSignUp) }

    var fullName by remember(customer.name) { mutableStateOf(customer.name) }
    var phone by remember(customer.phone, snapshot.shop.phone, selectedRole) {
        mutableStateOf(
            if (selectedRole == UserRole.CUSTOMER) {
                customer.phone.removePrefix("+91").trim()
            } else {
                snapshot.shop.phone.removePrefix("+91").trim()
            }
        )
    }
    var address by remember(customer.address) { mutableStateOf(customer.address) }
    var shopCode by remember { mutableStateOf("") }

    var ownerEmail by remember(snapshot.ownerEmail) { mutableStateOf(snapshot.ownerEmail) }
    var ownerShopCode by remember { mutableStateOf("") }
    var shopName by remember(snapshot.shop.name.en) { mutableStateOf(snapshot.shop.name.en) }
    var shopArea by remember(snapshot.shop.area.en) { mutableStateOf(snapshot.shop.area.en) }

    var otpSent by remember { mutableStateOf(false) }
    var otpCode by remember { mutableStateOf("") }
    var devOtpHint by remember { mutableStateOf<String?>(null) }
    var activeAuthShopCode by remember { mutableStateOf("") }
    var isSubmitting by remember { mutableStateOf(false) }
    var authError by remember { mutableStateOf<String?>(null) }

    val normalizedPhone = phone.filter { it.isDigit() || it == '+' }
    val digitsOnly = normalizedPhone.filter { it.isDigit() }
    val indian10 = if (digitsOnly.length > 10) digitsOnly.takeLast(10) else digitsOnly
    val phoneDigitsOk = indian10.length == 10 && indian10[0] in '6'..'9'
    val canSendOtp = if (selectedRole == UserRole.CUSTOMER) {
        phoneDigitsOk && (!isSignUp || fullName.isNotBlank())
    } else {
        val emailOk = ownerEmail.contains("@")
        phoneDigitsOk && (!isSignUp || (shopName.isNotBlank() && emailOk))
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(NeerColors.CanvasBackground)
            .verticalScroll(rememberScrollState())
    ) {
        // Cobalt Zepto Hero Header
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(NeerColors.HeroHeaderGradient)
                .padding(horizontal = 20.dp, vertical = 18.dp)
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
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = NeerColors.LemonVolt
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Bolt,
                                contentDescription = null,
                                tint = NeerColors.DeepCobalt,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = NeerColors.DeepCobalt
                            )
                        }
                    }
                    Text(
                        text = stringResource(
                            if (selectedRole == UserRole.CUSTOMER) R.string.role_customer
                            else R.string.role_owner
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        color = NeerColors.LemonVolt,
                        fontWeight = FontWeight.Bold
                    )
                }

                Text(
                    text = stringResource(
                        if (selectedRole == UserRole.CUSTOMER) R.string.auth_hero_title_customer
                        else R.string.auth_hero_title_owner
                    ),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White
                )
                Text(
                    text = stringResource(
                        if (selectedRole == UserRole.CUSTOMER) R.string.auth_hero_subtitle
                        else R.string.auth_owner_sub
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = NeerColors.TextOnBlueMuted
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Customer vs Shop Owner Switcher
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RolePillTab(
                    label = stringResource(R.string.role_customer),
                    icon = Icons.Outlined.Person,
                    selected = selectedRole == UserRole.CUSTOMER,
                    onClick = {
                        selectedRole = UserRole.CUSTOMER
                        otpSent = false
                        otpCode = ""
                    },
                    modifier = Modifier.weight(1f)
                )
                RolePillTab(
                    label = stringResource(R.string.role_owner),
                    icon = Icons.Outlined.Storefront,
                    selected = selectedRole == UserRole.OWNER,
                    onClick = {
                        selectedRole = UserRole.OWNER
                        otpSent = false
                        otpCode = ""
                    },
                    modifier = Modifier.weight(1f)
                )
            }

            // 2. Login vs Sign Up Segmented Bar
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = NeerColors.SurfaceWhite,
                border = BorderStroke(1.dp, NeerColors.CardStroke),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(modifier = Modifier.padding(4.dp)) {
                    ModeTogglePill(
                        label = stringResource(R.string.auth_mode_login),
                        selected = !isSignUp,
                        onClick = {
                            isSignUp = false
                            otpSent = false
                            otpCode = ""
                        },
                        modifier = Modifier.weight(1f)
                    )
                    ModeTogglePill(
                        label = stringResource(R.string.auth_mode_signup),
                        selected = isSignUp,
                        onClick = {
                            isSignUp = true
                            otpSent = false
                            otpCode = ""
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // 3. Credentials & Form Fields Card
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
                    if (selectedRole == UserRole.CUSTOMER) {
                        if (isSignUp && !otpSent) {
                            OutlinedTextField(
                                value = fullName,
                                onValueChange = { fullName = it },
                                label = { Text(stringResource(R.string.full_name_label)) },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = NeerColors.RoyalCobalt,
                                    unfocusedBorderColor = NeerColors.CardStroke
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        if (!otpSent) {
                            OutlinedTextField(
                                value = phone,
                                onValueChange = { input ->
                                    if (input.length <= 13 && input.all { it.isDigit() || it == '+' || it == ' ' }) {
                                        phone = input
                                    }
                                },
                                label = { Text(stringResource(R.string.phone_number_label)) },
                                prefix = {
                                    Text(
                                        text = "+91 ",
                                        fontWeight = FontWeight.Bold,
                                        color = NeerColors.DeepCobalt
                                    )
                                },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = NeerColors.RoyalCobalt,
                                    unfocusedBorderColor = NeerColors.CardStroke
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )

                            if (isSignUp) {
                                OutlinedTextField(
                                    value = address,
                                    onValueChange = { address = it },
                                    label = { Text(stringResource(R.string.delivery_address_label)) },
                                    placeholder = { Text(stringResource(R.string.delivery_address_hint)) },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = NeerColors.RoyalCobalt,
                                        unfocusedBorderColor = NeerColors.CardStroke
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = shopCode,
                                    onValueChange = { shopCode = it.uppercase() },
                                    label = { Text(stringResource(R.string.join_shop_cta)) },
                                    placeholder = { Text(stringResource(R.string.shop_code_hint)) },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = NeerColors.RoyalCobalt,
                                        unfocusedBorderColor = NeerColors.CardStroke
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    } else {
                        // Owner Login / Sign Up
                        if (!otpSent) {
                            OutlinedTextField(
                                value = ownerEmail,
                                onValueChange = { ownerEmail = it },
                                label = { Text(stringResource(R.string.owner_email_label)) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = NeerColors.RoyalCobalt,
                                    unfocusedBorderColor = NeerColors.CardStroke
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = phone,
                                onValueChange = { input ->
                                    if (input.length <= 13 && input.all { it.isDigit() || it == '+' || it == ' ' }) {
                                        phone = input
                                    }
                                },
                                label = { Text(stringResource(R.string.phone_number_label)) },
                                prefix = {
                                    Text(
                                        text = "+91 ",
                                        fontWeight = FontWeight.Bold,
                                        color = NeerColors.DeepCobalt
                                    )
                                },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = NeerColors.RoyalCobalt,
                                    unfocusedBorderColor = NeerColors.CardStroke
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )

                            if (isSignUp) {
                                OutlinedTextField(
                                    value = shopName,
                                    onValueChange = { shopName = it },
                                    label = { Text(stringResource(R.string.auth_shop_name_label)) },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = NeerColors.RoyalCobalt,
                                        unfocusedBorderColor = NeerColors.CardStroke
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = shopArea,
                                    onValueChange = { shopArea = it },
                                    label = { Text(stringResource(R.string.field_area)) },
                                    placeholder = { Text(stringResource(R.string.delivery_areas_hint)) },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = NeerColors.RoyalCobalt,
                                        unfocusedBorderColor = NeerColors.CardStroke
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            OutlinedTextField(
                                value = ownerShopCode,
                                onValueChange = { input ->
                                    ownerShopCode = input.uppercase().filter { it.isLetterOrDigit() || it == '_' || it == '-' }.take(20)
                                },
                                label = { Text(stringResource(R.string.auth_shop_code_label)) },
                                placeholder = { Text(if (isSignUp) "e.g. RAVI20" else snapshot.shop.code) },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = NeerColors.RoyalCobalt,
                                    unfocusedBorderColor = NeerColors.CardStroke
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    if (otpSent) {
                        if (!devOtpHint.isNullOrBlank()) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = NeerColors.LemonVolt.copy(alpha = 0.25f),
                                border = BorderStroke(1.dp, NeerColors.RoyalCobalt.copy(alpha = 0.35f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { otpCode = devOtpHint.orEmpty() }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Dev OTP: $devOtpHint (tap to fill)",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = NeerColors.DeepCobalt
                                    )
                                    Text(
                                        text = "Shop: $activeAuthShopCode",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = NeerColors.TextSecondary
                                    )
                                }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(
                                    R.string.auth_otp_sent_to,
                                    normalizedPhone.ifBlank { ownerEmail }
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                color = NeerColors.RoyalCobalt,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = stringResource(R.string.auth_edit_phone),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = NeerColors.DeepCobalt,
                                modifier = Modifier
                                    .clickable {
                                        otpSent = false
                                        otpCode = ""
                                    }
                                    .padding(horizontal = 6.dp, vertical = 4.dp)
                            )
                        }

                        OutlinedTextField(
                            value = otpCode,
                            onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) otpCode = it },
                            label = { Text(stringResource(R.string.enter_otp_label)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = NeerColors.RoyalCobalt,
                                unfocusedBorderColor = NeerColors.CardStroke
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            // Primary Action CTA
            if (!authError.isNullOrBlank()) {
                Text(
                    text = authError.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }
            val buttonEnabled = if (!otpSent) canSendOtp && !isSubmitting else otpCode.length == 6 && !isSubmitting
            val ctaLabel = when {
                otpSent -> stringResource(R.string.auth_verify_continue_cta)
                isSignUp -> stringResource(R.string.auth_create_account_cta)
                else -> stringResource(R.string.auth_continue_otp)
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        if (buttonEnabled) {
                            Brush.horizontalGradient(listOf(NeerColors.DeepCobalt, NeerColors.RoyalCobalt))
                        } else {
                            Brush.horizontalGradient(listOf(NeerColors.TextTertiary, NeerColors.TextTertiary))
                        }
                    )
                    .clickable(enabled = buttonEnabled) {
                        val authPhone = indian10
                        val generatedOwnerCode = run {
                            val prefix = shopName.uppercase().filter { it in 'A'..'Z' || it in '0'..'9' }.take(6).ifBlank { "NERZO" }
                            val suffix = indian10.takeLast(4).ifBlank { "1001" }
                            "${prefix}${suffix}"
                        }
                        val targetShopCode = if (otpSent && activeAuthShopCode.isNotBlank()) {
                            activeAuthShopCode
                        } else if (selectedRole == UserRole.CUSTOMER) {
                            shopCode.trim().uppercase().ifBlank { snapshot.shop.code }
                        } else {
                            ownerShopCode.trim().uppercase().ifBlank {
                                if (isSignUp) generatedOwnerCode else snapshot.shop.code
                            }
                        }
                        authError = null
                        if (!otpSent) {
                            isSubmitting = true
                            onSendOtp(authPhone, targetShopCode) { sentRemote, devOtp, errMsg ->
                                isSubmitting = false
                                if (sentRemote) {
                                    activeAuthShopCode = targetShopCode
                                    devOtpHint = devOtp
                                    otpSent = true
                                } else {
                                    authError = errMsg ?: "Unable to send OTP. Please check your connection and try again."
                                }
                            }
                        } else {
                            isSubmitting = true
                            onVerifyOtp(authPhone, otpCode, targetShopCode, selectedRole) { verifiedRemote, errMsg ->
                                isSubmitting = false
                                if (verifiedRemote) {
                                    if (selectedRole == UserRole.CUSTOMER) {
                                        onCustomerAuthSuccess(
                                            fullName.trim(),
                                            "+91 ${authPhone.removePrefix("+91")}",
                                            address.trim(),
                                            targetShopCode
                                        )
                                    } else {
                                        val finalEmail = ownerEmail.trim()
                                        onOwnerAuthSuccess(
                                            finalEmail,
                                            "+91 ${authPhone.removePrefix("+91")}",
                                            shopName.trim(),
                                            shopArea.trim(),
                                            targetShopCode
                                        )
                                    }
                                } else {
                                    authError = errMsg ?: "Invalid or expired OTP. Please verify and try again."
                                }
                            }
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (otpSent) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = NeerColors.LemonVolt,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Text(
                        text = ctaLabel,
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

@Composable
private fun RolePillTab(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) NeerColors.ActionBlueSoft else NeerColors.SurfaceWhite,
        border = BorderStroke(
            if (selected) 1.5.dp else 1.dp,
            if (selected) NeerColors.RoyalCobalt else NeerColors.CardStroke
        ),
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) NeerColors.DeepCobalt else NeerColors.TextSecondary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) NeerColors.DeepCobalt else NeerColors.TextPrimary
            )
        }
    }
}

@Composable
private fun ModeTogglePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(9.dp),
        color = if (selected) NeerColors.DeepCobalt else Color.Transparent,
        modifier = modifier
            .clip(RoundedCornerShape(9.dp))
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier.padding(vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) Color.White else NeerColors.TextSecondary
            )
        }
    }
}
