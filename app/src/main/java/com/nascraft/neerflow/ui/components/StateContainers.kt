package com.nascraft.neerflow.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.nascraft.neerflow.R
import com.nascraft.neerflow.data.model.UserRole
import com.nascraft.neerflow.ui.state.UiState
import com.nascraft.neerflow.ui.theme.NeerColors
import com.nascraft.neerflow.ui.theme.NeerDimens

@Composable
fun <T> StateContainer(
    state: UiState<T>,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable (T) -> Unit
) {
    Column(modifier = modifier.fillMaxWidth()) {
        when (state) {
            is UiState.Loading -> {
                SolidSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 36.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        CircularProgressIndicator(color = NeerColors.ElectricPurple)
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = stringResource(R.string.state_loading),
                            style = MaterialTheme.typography.bodyMedium,
                            color = NeerColors.TextSecondary,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            is UiState.Empty -> {
                MessageStateCard(
                    icon = Icons.Outlined.Inventory2,
                    iconTint = NeerColors.SkyGradientTop,
                    title = stringResource(R.string.state_empty_title),
                    subtitle = state.message ?: stringResource(R.string.state_empty_subtitle)
                )
            }

            is UiState.Error -> {
                MessageStateCard(
                    icon = Icons.Outlined.ErrorOutline,
                    iconTint = NeerColors.AccentRed,
                    title = stringResource(R.string.state_error_title),
                    subtitle = state.message ?: stringResource(R.string.state_error_subtitle),
                    actionLabel = stringResource(R.string.action_retry),
                    onAction = onRetry
                )
            }

            is UiState.Offline -> {
                OfflineBanner(onRetry = onRetry)
                Spacer(modifier = Modifier.height(12.dp))
                val cached = state.cachedData
                if (cached != null) {
                    content(cached)
                } else {
                    MessageStateCard(
                        icon = Icons.Outlined.CloudOff,
                        iconTint = NeerColors.WarningAmber,
                        title = stringResource(R.string.state_offline_title),
                        subtitle = stringResource(R.string.state_offline_subtitle),
                        actionLabel = stringResource(R.string.action_retry),
                        onAction = onRetry
                    )
                }
            }

            is UiState.Content -> {
                content(state.data)
            }
        }
    }
}

@Composable
private fun OfflineBanner(onRetry: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(NeerDimens.CardRadiusSmall),
        color = NeerColors.WarningAmberSoft,
        border = BorderStroke(1.dp, NeerColors.WarningAmber.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.CloudOff,
                contentDescription = null,
                tint = NeerColors.WarningAmber
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.state_offline_title),
                    style = MaterialTheme.typography.labelLarge,
                    color = NeerColors.TextPrimary
                )
                Text(
                    text = stringResource(R.string.state_offline_subtitle),
                    style = MaterialTheme.typography.labelMedium,
                    color = NeerColors.TextSecondary
                )
            }
            Text(
                text = stringResource(R.string.action_retry),
                style = MaterialTheme.typography.labelLarge,
                color = NeerColors.ElectricPurple,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clickable(onClick = onRetry)
                    .padding(6.dp)
            )
        }
    }
}

@Composable
private fun MessageStateCard(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    SolidSurfaceCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 26.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(44.dp)
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = NeerColors.TextPrimary,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = NeerColors.TextSecondary,
                textAlign = TextAlign.Center
            )
            if (actionLabel != null && onAction != null) {
                Spacer(modifier = Modifier.height(16.dp))
                PrimaryPillButton(text = actionLabel, onClick = onAction)
            }
        }
    }
}

@Composable
fun WorkspaceSheetContent(
    activeRole: UserRole,
    isCustomerSignedIn: Boolean,
    isOwnerSignedIn: Boolean,
    customerDisplay: String,
    ownerDisplay: String,
    onSelectRole: (UserRole) -> Unit,
    onOpenLogin: (UserRole) -> Unit,
    onLogout: () -> Unit
) {
    val roles = listOf(
        UserRole.CUSTOMER to R.string.role_customer,
        UserRole.OWNER to R.string.role_owner
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = stringResource(R.string.demo_sheet_title),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = NeerColors.TextPrimary
        )

        // Active Account Summary Card
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = NeerColors.ActionBlueSoft,
            border = BorderStroke(1.dp, NeerColors.RoyalCobalt.copy(alpha = 0.25f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(
                            if (activeRole == UserRole.CUSTOMER) R.string.signed_in_role_customer
                            else R.string.signed_in_role_owner
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = NeerColors.RoyalCobalt
                    )
                    Text(
                        text = if (activeRole == UserRole.CUSTOMER) customerDisplay else ownerDisplay,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = NeerColors.DeepCobalt
                    )
                }
                val isCurrentRoleSignedIn =
                    if (activeRole == UserRole.CUSTOMER) isCustomerSignedIn else isOwnerSignedIn
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (isCurrentRoleSignedIn) NeerColors.LemonVolt else NeerColors.DeepCobalt,
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .clickable {
                            if (isCurrentRoleSignedIn) onLogout() else onOpenLogin(activeRole)
                        }
                ) {
                    Text(
                        text = stringResource(
                            if (isCurrentRoleSignedIn) R.string.logout_cta else R.string.login_signup_cta
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (isCurrentRoleSignedIn) NeerColors.DeepCobalt else Color.White,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = stringResource(R.string.role_switcher_label),
                style = MaterialTheme.typography.labelLarge,
                color = NeerColors.TextSecondary
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                roles.forEach { (role, resId) ->
                    val selected = role == activeRole
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) NeerColors.DeepCobalt else NeerColors.NeutralSlateSoft,
                        border = BorderStroke(
                            1.dp,
                            if (selected) NeerColors.DeepCobalt else NeerColors.CardStroke
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onSelectRole(role) }
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = stringResource(resId),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (selected) Color.White else NeerColors.TextPrimary
                            )
                            Text(
                                text = stringResource(
                                    if (role == UserRole.CUSTOMER) {
                                        if (isCustomerSignedIn) R.string.profile_phone_verified
                                        else R.string.guest_browsing_badge
                                    } else {
                                        if (isOwnerSignedIn) R.string.profile_phone_verified
                                        else R.string.login_signup_cta
                                    }
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) NeerColors.LemonVolt else NeerColors.TextSecondary
                            )
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
    }
}
