
package com.nascraft.nerzo

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navDeepLink
import com.nascraft.nerzo.data.model.AppLanguage
import com.nascraft.nerzo.data.model.OrderItem
import com.nascraft.nerzo.data.model.OrderStatus
import com.nascraft.nerzo.data.model.PaymentMode
import com.nascraft.nerzo.data.model.UserRole
import com.nascraft.nerzo.data.repository.NerzoRepository
import com.nascraft.nerzo.data.repository.ShopSnapshot
import com.nascraft.nerzo.di.AppContainer
import com.nascraft.nerzo.navigation.NeerRoutes
import com.nascraft.nerzo.security.BiometricStepUpResult
import com.nascraft.nerzo.security.SubscriptionPaymentOutcome
import com.razorpay.PaymentData
import com.razorpay.PaymentResultWithDataListener
import com.nascraft.nerzo.ui.auth.ZeptoAuthSheetContent
import com.nascraft.nerzo.ui.components.FloatingBottomBar
import com.nascraft.nerzo.ui.components.InAppNudge
import com.nascraft.nerzo.ui.components.NavTabItem
import com.nascraft.nerzo.ui.components.NudgeActionType
import com.nascraft.nerzo.ui.components.SkyGradientBackground
import com.nascraft.nerzo.ui.components.StickyCartBar
import com.nascraft.nerzo.ui.components.StorefrontTopHeader
import com.nascraft.nerzo.ui.components.WorkspaceSheetContent
import com.nascraft.nerzo.ui.components.ZeptoInAppNudgePopup
import kotlinx.coroutines.delay
import com.nascraft.nerzo.ui.customer.CheckoutSheetContent
import com.nascraft.nerzo.ui.customer.CustomerHomeFoundation
import com.nascraft.nerzo.ui.customer.CustomerOrdersScreen
import com.nascraft.nerzo.ui.customer.CustomerProfileScreen
import com.nascraft.nerzo.ui.customer.CustomerShopScreen
import com.nascraft.nerzo.ui.onboarding.OwnerSetupSheetContent
import com.nascraft.nerzo.ui.onboarding.PlansAndRazorpaySheetContent
import com.nascraft.nerzo.ui.onboarding.ReadOnlyGateBanner
import com.nascraft.nerzo.ui.owner.OwnerCustomersBillingScreen
import com.nascraft.nerzo.ui.owner.OwnerDashboardScreen
import com.nascraft.nerzo.ui.owner.OwnerOrdersScreen
import com.nascraft.nerzo.ui.owner.OwnerStockScreen
import com.nascraft.nerzo.ui.theme.NeerColors
import com.nascraft.nerzo.ui.theme.NerzoTheme
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity(), PaymentResultWithDataListener {

    private lateinit var appContainer: AppContainer

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        val container = (application as NerzoApp).container
        appContainer = container
        val repository = container.repository

        setContent {
            NerzoTheme {
                NerzoRoot(
                    activity = this@MainActivity,
                    container = container,
                    repository = repository,
                    onLanguageChange = { lang ->
                        repository.setLanguage(lang)
                        AppCompatDelegate.setApplicationLocales(
                            LocaleListCompat.forLanguageTags(lang.tag)
                        )
                    }
                )
            }
        }
    }

    override fun onPaymentSuccess(razorpayPaymentId: String?, paymentData: PaymentData?) {
        appContainer.razorpayBillingManager.handleRazorpaySuccess(razorpayPaymentId, paymentData)
    }

    override fun onPaymentError(code: Int, response: String?, paymentData: PaymentData?) {
        appContainer.razorpayBillingManager.handleRazorpayError(code, response)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NerzoRoot(
    activity: AppCompatActivity,
    container: AppContainer,
    repository: NerzoRepository,
    onLanguageChange: (AppLanguage) -> Unit
) {
    val snapshot by repository.snapshot.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route ?: NeerRoutes.CUSTOMER_HOME

    var showWorkspaceSheet by remember { mutableStateOf(false) }
    var showAuthSheet by remember { mutableStateOf(false) }
    var authInitialRole by remember { mutableStateOf(UserRole.CUSTOMER) }
    var authInitialSignUp by remember { mutableStateOf(false) }
    var showOwnerSetupSheet by remember { mutableStateOf(false) }
    var ownerOrdersSection by remember { mutableIntStateOf(0) }
    var showCheckoutSheet by remember { mutableStateOf(false) }
    var pendingCheckoutSubmission by remember {
        mutableStateOf<Triple<String, PaymentMode, Pair<String, String>>?>(null)
    }
    var showUpgradeSheet by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategoryId by remember { mutableStateOf<String?>(null) }
    var openOrdersOnRecurring by remember { mutableStateOf(false) }
    val cartQuantities = remember { mutableStateMapOf<String, Int>() }
    var activeNudge by remember { mutableStateOf<InAppNudge?>(null) }
    var dismissedNudgeIds by remember { mutableStateOf(setOf<String>()) }
    var pendingDeepLinkShopCode by remember { mutableStateOf<String?>(null) }
    var handledDeepLinkCode by remember { mutableStateOf<String?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current

    fun performLogout() {
        coroutineScope.launch {
            container.razorpayBillingManager.clearPendingSession()
            container.apiClient.logout()
            cartQuantities.clear()
            pendingCheckoutSubmission = null
            repository.wipeLocalData()
            repository.setRole(UserRole.CUSTOMER)
            navController.navigate(NeerRoutes.CUSTOMER_HOME) {
                popUpTo(0) { inclusive = true }
                launchSingleTop = true
            }
            snackbarHostState.showSnackbar(context.getString(R.string.logged_out_toast))
        }
    }

    fun submitCartOrder(address: String, paymentMode: PaymentMode, slotEn: String, slotTa: String) {
        val orderItems = cartQuantities.entries.mapNotNull { (prodId, qty) ->
            val prod = snapshot.products.firstOrNull { it.id == prodId } ?: return@mapNotNull null
            OrderItem(prod.id, prod.name, prod.priceInr, qty)
        }
        if (orderItems.isNotEmpty()) {
            val placed = repository.placeOrder(
                customerId = snapshot.activeCustomerId,
                items = orderItems,
                paymentMode = paymentMode,
                slotEn = slotEn,
                slotTa = slotTa,
                deliveryAddress = address
            )
            cartQuantities.clear()
            showCheckoutSheet = false
            coroutineScope.launch {
                snackbarHostState.showSnackbar(
                    context.getString(R.string.order_placed_toast, placed.orderNumber)
                )
            }
        }
    }

    fun runWithStepUp(onAuthorized: () -> Unit) {
        if (container.tokenStore.hasValidStepUp()) {
            onAuthorized()
            return
        }
        coroutineScope.launch {
            when (
                container.biometricStepUpManager.promptStepUp(
                    activity = activity,
                    title = context.getString(R.string.biometric_stepup_title),
                    subtitle = context.getString(R.string.biometric_stepup_sub)
                )
            ) {
                BiometricStepUpResult.Authenticated -> {
                    val issued = container.apiClient.requestStepUp()
                    if (issued) {
                        onAuthorized()
                    } else {
                        snackbarHostState.showSnackbar(context.getString(R.string.biometric_failed_toast))
                    }
                }
                BiometricStepUpResult.Unavailable,
                is BiometricStepUpResult.CancelledOrFailed -> {
                    snackbarHostState.showSnackbar(
                        context.getString(R.string.biometric_failed_toast)
                    )
                }
            }
        }
    }

    val bottomTabs = remember(snapshot.activeRole, snapshot.language) {
        tabsForRole(snapshot.activeRole)
    }

    val customer = snapshot.customers.first { it.id == snapshot.activeCustomerId }
    val displayName = when (snapshot.activeRole) {
        UserRole.CUSTOMER -> customer.name.substringBefore(" ").trim()
        UserRole.OWNER -> stringResource(R.string.role_owner)
    }
    val greeting = if (displayName.isBlank()) {
        stringResource(R.string.greeting_welcome)
    } else {
        stringResource(R.string.greeting_hello, displayName)
    }

    val cartItemCount = cartQuantities.values.sum()
    val cartTotalInr = cartQuantities.entries.sumOf { (prodId, qty) ->
        val prod = snapshot.products.firstOrNull { it.id == prodId }
        (prod?.priceInr ?: 0) * qty
    }

    val isCustomerHome = snapshot.activeRole == UserRole.CUSTOMER &&
        currentRoute == NeerRoutes.CUSTOMER_HOME

    // Ensure app always starts on Customer Home before verified OWNER session exists
    LaunchedEffect(Unit) {
        if (snapshot.activeRole == UserRole.OWNER &&
            (!snapshot.isOwnerSignedUp || container.tokenStore.getAuthenticatedRole() != "OWNER")
        ) {
            repository.setRole(UserRole.CUSTOMER)
        }
    }

    LaunchedEffect(isCustomerHome, cartItemCount, showWorkspaceSheet, showAuthSheet, showCheckoutSheet) {
        if (!isCustomerHome || showWorkspaceSheet || showAuthSheet || showCheckoutSheet) {
            activeNudge = null
            return@LaunchedEffect
        }
        val thirstyNudge = InAppNudge(
            id = "nudge_thirsty",
            titleRes = R.string.nudge_thirsty_title,
            subtitleRes = R.string.nudge_thirsty_sub,
            ctaRes = R.string.nudge_thirsty_cta,
            imageRes = R.drawable.img_water_can_20l,
            action = NudgeActionType.ADD_WATER_CAN
        )
        val staplesNudge = InAppNudge(
            id = "nudge_staples",
            titleRes = R.string.nudge_staples_title,
            subtitleRes = R.string.nudge_staples_sub,
            ctaRes = R.string.nudge_staples_cta,
            imageRes = R.drawable.img_rice_bag,
            action = NudgeActionType.FILTER_RICE_DAL
        )
        val passNudge = InAppNudge(
            id = "nudge_pass",
            titleRes = R.string.nudge_pass_title,
            subtitleRes = R.string.nudge_pass_sub,
            ctaRes = R.string.nudge_pass_cta,
            imageRes = R.drawable.img_water_can_10l,
            action = NudgeActionType.SETUP_WEEKLY_PASS
        )

        if (cartItemCount == 0 && "nudge_thirsty" !in dismissedNudgeIds) {
            delay(1400)
            activeNudge = thirstyNudge
        } else if (cartItemCount > 0 && "nudge_staples" !in dismissedNudgeIds) {
            delay(1000)
            activeNudge = staplesNudge
        } else if (snapshot.recurringPlans.isEmpty() && "nudge_pass" !in dismissedNudgeIds) {
            delay(1600)
            activeNudge = passNudge
        }
    }

    SkyGradientBackground {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize()) {
                val showGuestLoginPill = snapshot.activeRole == UserRole.CUSTOMER && !customer.isPhoneVerified
                StorefrontTopHeader(
                    greeting = greeting,
                    shopName = if (isCustomerHome && !customer.isPhoneVerified) {
                        stringResource(R.string.brand_slogan)
                    } else {
                        snapshot.shop.name.resolve(snapshot.language)
                    },
                    searchQuery = searchQuery,
                    onSearchQueryChange = { searchQuery = it },
                    currentLanguage = snapshot.language,
                    onLanguageChange = onLanguageChange,
                    onRoleSettingsClick = { showWorkspaceSheet = true },
                    showSearchBar = isCustomerHome,
                    showSettingsButton = !showGuestLoginPill,
                    showLoginPill = showGuestLoginPill,
                    onLoginClick = {
                        authInitialRole = UserRole.CUSTOMER
                        authInitialSignUp = false
                        showAuthSheet = true
                    }
                )

                val data = snapshot

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(
                            start = 20.dp,
                            end = 20.dp,
                            top = 18.dp,
                            bottom = if (cartItemCount > 0) 88.dp else 24.dp
                        )
                ) {
                    NavHost(
                        navController = navController,
                        startDestination = NeerRoutes.CUSTOMER_HOME,
                        modifier = Modifier.fillMaxWidth(),
                        enterTransition = {
                            fadeIn(tween(220)) + slideInHorizontally(tween(240)) { it / 18 }
                        },
                        exitTransition = {
                            fadeOut(tween(170)) + slideOutHorizontally(tween(200)) { -it / 22 }
                        },
                        popEnterTransition = {
                            fadeIn(tween(220)) + slideInHorizontally(tween(240)) { -it / 18 }
                        },
                        popExitTransition = {
                            fadeOut(tween(170)) + slideOutHorizontally(tween(200)) { it / 22 }
                        }
                    ) {
                            composable(
                                route = NeerRoutes.CUSTOMER_HOME,
                                deepLinks = listOf(
                                    navDeepLink { uriPattern = "nerzo://join/{shopCode}" },
                                    navDeepLink { uriPattern = "https://nerzo.app/join/{shopCode}" }
                                )
                            ) { backStackEntry ->
                                val deepLinkShopCode = backStackEntry.arguments?.getString("shopCode")
                                LaunchedEffect(deepLinkShopCode) {
                                    val cleanCode = deepLinkShopCode?.trim()?.uppercase().orEmpty()
                                    val validCodeRegex = Regex("^[A-Za-z0-9_-]{2,32}$")
                                    if (cleanCode.isNotEmpty() &&
                                        validCodeRegex.matches(cleanCode) &&
                                        cleanCode != handledDeepLinkCode &&
                                        cleanCode != data.shop.code.uppercase()
                                    ) {
                                        handledDeepLinkCode = cleanCode
                                        pendingDeepLinkShopCode = cleanCode
                                    }
                                }
                                CustomerHomeFoundation(
                                    snapshot = data,
                                    searchQuery = searchQuery,
                                    selectedCategoryId = selectedCategoryId,
                                    onSelectCategory = { selectedCategoryId = it },
                                    cartQuantities = cartQuantities,
                                    onIncrementProduct = { product ->
                                        cartQuantities[product.id] = (cartQuantities[product.id] ?: 0) + 1
                                    },
                                    onDecrementProduct = { product ->
                                        val next = (cartQuantities[product.id] ?: 0) - 1
                                        if (next <= 0) cartQuantities.remove(product.id)
                                        else cartQuantities[product.id] = next
                                    },
                                    onCreateWeeklyPass = { product ->
                                        repository.createRecurringPlan(data.activeCustomerId, product, 5)
                                        coroutineScope.launch {
                                            snackbarHostState.showSnackbar(
                                                context.getString(R.string.pass_created_toast)
                                            )
                                        }
                                    },
                                    onTogglePassPause = { planId ->
                                        repository.toggleRecurringPause(planId)
                                    }
                                )
                            }
                            composable(NeerRoutes.CUSTOMER_SHOP) {
                                CustomerShopScreen(
                                    snapshot = data,
                                    selectedCategoryId = selectedCategoryId,
                                    onSelectCategory = { selectedCategoryId = it },
                                    cartQuantities = cartQuantities,
                                    onIncrementProduct = { product ->
                                        cartQuantities[product.id] = (cartQuantities[product.id] ?: 0) + 1
                                    },
                                    onDecrementProduct = { product ->
                                        val next = (cartQuantities[product.id] ?: 0) - 1
                                        if (next <= 0) cartQuantities.remove(product.id)
                                        else cartQuantities[product.id] = next
                                    },
                                    onOpenRecurringTab = {
                                        openOrdersOnRecurring = true
                                        navController.navigate(NeerRoutes.CUSTOMER_ORDERS) {
                                            launchSingleTop = true
                                        }
                                    }
                                )
                            }
                            composable(NeerRoutes.CUSTOMER_ORDERS) {
                                CustomerOrdersScreen(
                                    snapshot = data,
                                    initialTabRecurring = openOrdersOnRecurring,
                                    onBrowseShopClick = {
                                        openOrdersOnRecurring = false
                                        navController.navigate(NeerRoutes.CUSTOMER_SHOP) {
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    onReorder = { order ->
                                        order.items.forEach { item ->
                                            cartQuantities[item.productId] =
                                                (cartQuantities[item.productId] ?: 0) + item.quantity
                                        }
                                        coroutineScope.launch {
                                            snackbarHostState.showSnackbar(
                                                context.getString(R.string.reordered_toast)
                                            )
                                        }
                                    },
                                    onCancelOrder = { orderId ->
                                        repository.cancelOrder(orderId)
                                    },
                                    onRateOrder = { orderId, rating ->
                                        repository.rateOrder(orderId, rating)
                                    },
                                    onSaveRecurringPlan = { planId, product, qty, dayEn, dayTa, slotEn, slotTa ->
                                        repository.saveRecurringPlan(
                                            planId = planId,
                                            customerId = data.activeCustomerId,
                                            product = product,
                                            quantity = qty,
                                            dayEn = dayEn,
                                            dayTa = dayTa,
                                            slotEn = slotEn,
                                            slotTa = slotTa
                                        )
                                        if (planId == null) {
                                            coroutineScope.launch {
                                                snackbarHostState.showSnackbar(
                                                    context.getString(R.string.pass_created_toast)
                                                )
                                            }
                                        }
                                    },
                                    onSkipNextRecurring = { planId ->
                                        repository.skipNextRecurring(planId)
                                    },
                                    onPauseRecurringForDays = { planId, days ->
                                        repository.pauseRecurringForDays(planId, days)
                                    },
                                    onDeleteRecurringPlan = { planId ->
                                        repository.cancelRecurringPlan(planId)
                                    }
                                )
                            }
                            composable(NeerRoutes.CUSTOMER_PROFILE) {
                                CustomerProfileScreen(
                                    snapshot = data,
                                    onLanguageChange = onLanguageChange,
                                    onUpdateProfile = { name, phone, address, verified ->
                                        val addressChanged = address.trim() != customer.address.trim() && address.isNotBlank()
                                        val commit = {
                                            repository.updateCustomerProfile(
                                                customerId = data.activeCustomerId,
                                                name = name,
                                                phone = phone,
                                                address = address,
                                                isPhoneVerified = verified
                                            )
                                        }
                                        if (addressChanged) runWithStepUp(commit) else commit()
                                    },
                                    onToggleNotifications = { enabled ->
                                        repository.setCustomerNotifications(data.activeCustomerId, enabled)
                                    },
                                    onConnectShopCode = { code ->
                                        repository.connectToShopByCode(code)
                                        coroutineScope.launch {
                                            snackbarHostState.showSnackbar(
                                                context.getString(
                                                    R.string.shop_connected_toast,
                                                    code.trim().uppercase()
                                                )
                                            )
                                        }
                                    },
                                    onOpenWorkspaceSettings = { showWorkspaceSheet = true },
                                    onOpenAuthSheet = {
                                        authInitialRole = UserRole.CUSTOMER
                                        authInitialSignUp = false
                                        showAuthSheet = true
                                    },
                                    onSendOtp = { phone, onDone ->
                                        coroutineScope.launch {
                                            val ok = container.apiClient.sendOtp(phone, data.shop.code)
                                            onDone(ok)
                                        }
                                    },
                                    onVerifyOtp = { phone, otp, onDone ->
                                        coroutineScope.launch {
                                            val ok = container.apiClient.verifyOtpAndSaveSession(
                                                phone = phone,
                                                otp = otp,
                                                shopCode = data.shop.code,
                                                role = data.activeRole.name
                                            )
                                            onDone(ok)
                                        }
                                    },
                                    onLogout = { performLogout() }
                                )
                            }

                            composable(NeerRoutes.OWNER_DASHBOARD) {
                                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    if (data.shop.isReadOnly) {
                                        ReadOnlyGateBanner(onUpgradeClick = { showUpgradeSheet = true })
                                    }
                                    OwnerDashboardScreen(
                                        snapshot = data,
                                        onNavigateOrders = {
                                            ownerOrdersSection = 0
                                            navController.navigate(NeerRoutes.OWNER_ORDERS) {
                                                launchSingleTop = true
                                                restoreState = true
                                            }
                                        },
                                        onNavigateDeliveries = {
                                            ownerOrdersSection = 1
                                            navController.navigate(NeerRoutes.OWNER_ORDERS) {
                                                launchSingleTop = true
                                                restoreState = true
                                            }
                                        },
                                        onNavigateCustomers = {
                                            navController.navigate(NeerRoutes.OWNER_CUSTOMERS) {
                                                launchSingleTop = true
                                                restoreState = true
                                            }
                                        },
                                        onNavigateStock = {
                                            navController.navigate(NeerRoutes.OWNER_STOCK) {
                                                launchSingleTop = true
                                                restoreState = true
                                            }
                                        },
                                        onUpgradePlanClick = { showUpgradeSheet = true },
                                        onOpenSetupSheet = { showOwnerSetupSheet = true },
                                        onAddStaff = { staffName ->
                                            if (data.shop.isReadOnly) showUpgradeSheet = true
                                            else repository.addStaffMember(staffName)
                                        },
                                        onSaveShopDetails = { nameEn, nameTa, areaEn, areaTa, address, phone ->
                                            if (data.shop.isReadOnly) {
                                                showUpgradeSheet = true
                                            } else {
                                                repository.updateShopDetails(nameEn, nameTa, areaEn, areaTa, address, phone)
                                                coroutineScope.launch {
                                                    snackbarHostState.showSnackbar(
                                                        context.getString(R.string.shop_details_saved_toast)
                                                    )
                                                }
                                            }
                                        }
                                    )
                                }
                            }
                            composable(NeerRoutes.OWNER_ORDERS) {
                                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    if (data.shop.isReadOnly) {
                                        ReadOnlyGateBanner(onUpgradeClick = { showUpgradeSheet = true })
                                    }
                                    OwnerOrdersScreen(
                                        snapshot = data,
                                        initialSection = ownerOrdersSection,
                                        onUpdateOrderStatus = { orderId, status, assignedTo ->
                                            if (data.shop.isReadOnly) showUpgradeSheet = true
                                            else repository.updateOrderStatus(orderId, status, assignedTo)
                                        },
                                        onQuickMarkDelivered = { order ->
                                            if (data.shop.isReadOnly) {
                                                showUpgradeSheet = true
                                            } else {
                                                val cans = order.items
                                                    .filter { it.productId.contains("can") }
                                                    .sumOf { it.quantity }
                                                val cash = if (order.paymentMode == PaymentMode.CASH_ON_DELIVERY) {
                                                    order.totalInr
                                                } else {
                                                    0
                                                }
                                                repository.markDelivered(order.id, cans, cash)
                                                coroutineScope.launch {
                                                    snackbarHostState.showSnackbar(
                                                        context.getString(R.string.delivered_toast)
                                                    )
                                                }
                                            }
                                        },
                                        onToggleOfflineMode = { offline ->
                                            repository.setDeliveryOfflineMode(offline)
                                        },
                                        onSyncPending = {
                                            repository.syncOfflineDeliveries()
                                            coroutineScope.launch {
                                                snackbarHostState.showSnackbar(
                                                    context.getString(R.string.delivered_toast)
                                                )
                                            }
                                        },
                                        onCompleteDelivery = { orderId, emptyCans, cashCollected ->
                                            val wasOffline = data.isDeliveryOfflineMode
                                            repository.completeDelivery(orderId, emptyCans, cashCollected)
                                            coroutineScope.launch {
                                                snackbarHostState.showSnackbar(
                                                    context.getString(
                                                        if (wasOffline) R.string.queued_offline_toast
                                                        else R.string.delivered_toast
                                                    )
                                                )
                                            }
                                        }
                                    )
                                }
                            }
                            composable(NeerRoutes.OWNER_CUSTOMERS) {
                                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    if (data.shop.isReadOnly) {
                                        ReadOnlyGateBanner(onUpgradeClick = { showUpgradeSheet = true })
                                    }
                                    OwnerCustomersBillingScreen(
                                        snapshot = data,
                                        onAddCustomer = { name, phone, areaEn, address, initialCans ->
                                            if (data.shop.isReadOnly) showUpgradeSheet = true
                                            else repository.addCustomer(name, phone, areaEn, address, initialCans)
                                        },
                                        onRecordPayment = { customerId, amountInr, channel ->
                                            if (data.shop.isReadOnly) {
                                                showUpgradeSheet = true
                                            } else {
                                                runWithStepUp {
                                                    repository.recordCustomerPayment(customerId, amountInr, channel)
                                                    coroutineScope.launch {
                                                        snackbarHostState.showSnackbar(
                                                            context.getString(R.string.payment_recorded_toast)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    )
                                }
                            }
                            composable(NeerRoutes.OWNER_STOCK) {
                                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    if (data.shop.isReadOnly) {
                                        ReadOnlyGateBanner(onUpgradeClick = { showUpgradeSheet = true })
                                    }
                                    OwnerStockScreen(
                                        snapshot = data,
                                        onSaveProduct = { id, catId, nEn, nTa, uEn, uTa, price, stock, reorder, avail ->
                                            if (data.shop.isReadOnly) showUpgradeSheet = true
                                            else repository.saveProduct(id, catId, nEn, nTa, uEn, uTa, price, stock, reorder, avail)
                                        },
                                        onAddBatch = { prodId, code, qty, expLabel, days ->
                                            if (data.shop.isReadOnly) showUpgradeSheet = true
                                            else repository.addInventoryBatch(prodId, code, qty, expLabel, days)
                                        },
                                        onAdjustConsumable = { conId, delta ->
                                            if (data.shop.isReadOnly) showUpgradeSheet = true
                                            else repository.adjustConsumable(conId, delta)
                                        },
                                        onAddExpense = { catEn, catTa, amt, note ->
                                            if (data.shop.isReadOnly) showUpgradeSheet = true
                                            else repository.addExpense(catEn, catTa, amt, note)
                                        }
                                    )
                                }
                            }

                        }
                    }

                if (bottomTabs.isNotEmpty()) {
                    val navItems = bottomTabs.map { (route, labelRes, icon) ->
                        NavTabItem(route = route, label = stringResource(labelRes), icon = icon)
                    }
                    FloatingBottomBar(
                        items = navItems,
                        currentRoute = currentRoute,
                        onSelectTab = { route ->
                            if (route == NeerRoutes.CUSTOMER_ORDERS) {
                                openOrdersOnRecurring = false
                            }
                            navController.navigate(route) {
                                launchSingleTop = true
                                restoreState = true
                            }
                        }
                    )
                }
            }

            // Zepto-style playful floating in-app popup message
            ZeptoInAppNudgePopup(
                nudge = if (isCustomerHome) activeNudge else null,
                onActionClick = { nudge ->
                    dismissedNudgeIds = dismissedNudgeIds + nudge.id
                    activeNudge = null
                    when (nudge.action) {
                        NudgeActionType.ADD_WATER_CAN -> {
                            cartQuantities["prod_20l_can"] = (cartQuantities["prod_20l_can"] ?: 0) + 1
                        }
                        NudgeActionType.FILTER_RICE_DAL -> {
                            selectedCategoryId = "cat_rice"
                        }
                        NudgeActionType.SETUP_WEEKLY_PASS -> {
                            val canProd = snapshot.products.firstOrNull { it.id == "prod_20l_can" }
                                ?: snapshot.products.firstOrNull()
                            if (canProd != null && snapshot.recurringPlans.isEmpty()) {
                                repository.createRecurringPlan(snapshot.activeCustomerId, canProd, 5)
                                coroutineScope.launch {
                                    snackbarHostState.showSnackbar(
                                        context.getString(R.string.pass_created_toast)
                                    )
                                }
                            }
                        }
                    }
                },
                onDismiss = {
                    activeNudge?.let { dismissedNudgeIds = dismissedNudgeIds + it.id }
                    activeNudge = null
                },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(
                        start = 16.dp,
                        end = 16.dp,
                        bottom = if (cartItemCount > 0) 154.dp else 86.dp
                    )
            )

            // Sticky Zepto / Swiggy style Cart Bar docked cleanly right above the bottom nav bar
            AnimatedVisibility(
                visible = cartItemCount > 0 && snapshot.activeRole == UserRole.CUSTOMER,
                enter = slideInVertically { it },
                exit = slideOutVertically { it },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(start = 16.dp, end = 16.dp, bottom = 84.dp)
            ) {
                StickyCartBar(
                    itemCount = cartItemCount,
                    totalInr = cartTotalInr,
                    onCheckoutClick = { showCheckoutSheet = true }
                )
            }

            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 86.dp, start = 16.dp, end = 16.dp)
            )
        }

        if (showCheckoutSheet && cartItemCount > 0) {
            ModalBottomSheet(
                onDismissRequest = { showCheckoutSheet = false },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                containerColor = NeerColors.CanvasBackground,
                dragHandle = null
            ) {
                CheckoutSheetContent(
                    snapshot = snapshot,
                    cartQuantities = cartQuantities,
                    onIncrementProduct = { product ->
                        cartQuantities[product.id] = (cartQuantities[product.id] ?: 0) + 1
                    },
                    onDecrementProduct = { product ->
                        val next = (cartQuantities[product.id] ?: 0) - 1
                        if (next <= 0) cartQuantities.remove(product.id)
                        else cartQuantities[product.id] = next
                    },
                    onConfirmOrder = { address, paymentMode, slotEn, slotTa ->
                        if (!customer.isPhoneVerified) {
                            pendingCheckoutSubmission = Triple(address, paymentMode, slotEn to slotTa)
                            authInitialRole = UserRole.CUSTOMER
                            authInitialSignUp = true
                            showAuthSheet = true
                        } else {
                            submitCartOrder(address, paymentMode, slotEn, slotTa)
                        }
                    }
                )
            }
        }

        fun executeSubscriptionPayment(planId: String, isAnnual: Boolean, onSuccessClose: () -> Unit) {
            val tier = snapshot.subscriptionPlans.firstOrNull { it.id.equals(planId, ignoreCase = true) }
            val subtotalInr = if (tier != null) {
                if (isAnnual) tier.annualPriceInr else tier.monthlyPriceInr
            } else {
                if (isAnnual) 9990 else 999
            }
            val gstInr = (subtotalInr * 18 + 50) / 100
            val expectedPaise = (subtotalInr + gstInr) * 100L

            runWithStepUp {
                container.razorpayBillingManager.startOwnerSubscriptionPayment(
                    activity = activity,
                    planId = planId,
                    isAnnual = isAnnual,
                    expectedPaise = expectedPaise,
                    ownerEmail = snapshot.ownerEmail,
                    ownerPhone = snapshot.shop.phone,
                    shopCode = snapshot.shop.code
                ) { outcome ->
                    when (outcome) {
                        is SubscriptionPaymentOutcome.Verified -> {
                            repository.upgradeSubscription(planId, isAnnual)
                            onSuccessClose()
                            coroutineScope.launch {
                                snackbarHostState.showSnackbar(
                                    context.getString(R.string.plan_upgraded_toast, planId.uppercase())
                                )
                            }
                        }
                        SubscriptionPaymentOutcome.LocalOfflineFallback -> {
                            coroutineScope.launch {
                                snackbarHostState.showSnackbar("Payment requires active online verification")
                            }
                        }
                        is SubscriptionPaymentOutcome.Failed -> {
                            coroutineScope.launch {
                                snackbarHostState.showSnackbar(outcome.reason)
                            }
                        }
                    }
                }
            }
        }

        if (showOwnerSetupSheet) {
            ModalBottomSheet(
                onDismissRequest = { showOwnerSetupSheet = false },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                containerColor = NeerColors.SurfaceWhite
            ) {
                OwnerSetupSheetContent(
                    snapshot = snapshot,
                    onSignUpOwner = { email ->
                        repository.signUpOwner(email)
                    },
                    onSaveShopWizard = { nEn, nTa, areasCsv, addr, phone ->
                        repository.setupShopWizard(nEn, nTa, areasCsv, addr, phone)
                    },
                    onToggleChecklistStep = { stepId ->
                        repository.toggleOnboardingStep(stepId)
                    },
                    onUpgradeSubscription = { planId, isAnnual ->
                        executeSubscriptionPayment(planId, isAnnual) {}
                    },
                    onDone = { showOwnerSetupSheet = false }
                )
            }
        }

        if (showUpgradeSheet) {
            ModalBottomSheet(
                onDismissRequest = { showUpgradeSheet = false },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                containerColor = NeerColors.SurfaceWhite
            ) {
                PlansAndRazorpaySheetContent(
                    snapshot = snapshot,
                    onUpgradeComplete = { planId, isAnnual ->
                        executeSubscriptionPayment(planId, isAnnual) {
                            showUpgradeSheet = false
                        }
                    }
                )
            }
        }

        if (showWorkspaceSheet) {
            ModalBottomSheet(
                onDismissRequest = { showWorkspaceSheet = false },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                containerColor = NeerColors.SurfaceWhite
            ) {
                WorkspaceSheetContent(
                    activeRole = snapshot.activeRole,
                    isCustomerSignedIn = customer.isPhoneVerified,
                    isOwnerSignedIn = snapshot.isOwnerSignedUp,
                    customerDisplay = customer.name.ifBlank { stringResource(R.string.guest_browsing_badge) },
                    ownerDisplay = snapshot.ownerEmail.ifBlank { snapshot.shop.name.resolve(snapshot.language) },
                    onSelectRole = { role ->
                        showWorkspaceSheet = false
                        val hasVerifiedOwnerSession = snapshot.isOwnerSignedUp &&
                            container.tokenStore.getAuthenticatedRole() == "OWNER"
                        if (role == UserRole.OWNER && !hasVerifiedOwnerSession) {
                            authInitialRole = UserRole.OWNER
                            authInitialSignUp = true
                            showAuthSheet = true
                        } else {
                            repository.setRole(role)
                            val target = startRouteForRole(role)
                            navController.navigate(target) {
                                popUpTo(0) { inclusive = true }
                                launchSingleTop = true
                            }
                        }
                    },
                    onOpenLogin = { role ->
                        showWorkspaceSheet = false
                        authInitialRole = role
                        authInitialSignUp = false
                        showAuthSheet = true
                    },
                    onLogout = {
                        showWorkspaceSheet = false
                        performLogout()
                    }
                )
            }
        }

        if (showAuthSheet) {
            ModalBottomSheet(
                onDismissRequest = {
                    showAuthSheet = false
                    pendingCheckoutSubmission = null
                },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                containerColor = NeerColors.CanvasBackground,
                dragHandle = null
            ) {
                ZeptoAuthSheetContent(
                    snapshot = snapshot,
                    initialRole = authInitialRole,
                    initialSignUp = authInitialSignUp,
                    onSendOtp = { phone, targetShopCode, onDone ->
                        coroutineScope.launch {
                            val result = container.apiClient.sendOtpDetailed(phone, targetShopCode)
                            result.onSuccess { dto ->
                                onDone(true, dto.devOtpPreview, null)
                            }.onFailure { err ->
                                onDone(false, null, err.message)
                            }
                        }
                    },
                    onVerifyOtp = { phone, otp, targetShopCode, role, onDone ->
                        coroutineScope.launch {
                            val result = container.apiClient.verifyOtpDetailed(
                                phone = phone,
                                otp = otp,
                                shopCode = targetShopCode,
                                role = role.name
                            )
                            result.onSuccess { pair ->
                                val resolvedCode = pair.shopId.removePrefix("shop_").uppercase().ifBlank { targetShopCode }
                                repository.refreshFromServer(resolvedCode)
                                onDone(true, null)
                            }.onFailure { err ->
                                onDone(false, err.message)
                            }
                        }
                    },
                    onCustomerAuthSuccess = { name, phone, address, shopCode ->
                        val effectiveShop = shopCode.trim().uppercase().ifBlank { snapshot.shop.code }
                        if (shopCode.isNotBlank() && !effectiveShop.equals(snapshot.shop.code, ignoreCase = true)) {
                            repository.connectToShopByCode(effectiveShop)
                        }
                        repository.updateCustomerProfile(
                            customerId = repository.snapshot.value.activeCustomerId,
                            name = name.ifBlank { customer.name },
                            phone = phone,
                            address = address.ifBlank { customer.address },
                            isPhoneVerified = true
                        )
                        repository.setRole(UserRole.CUSTOMER)
                        coroutineScope.launch {
                            repository.refreshFromServer(effectiveShop)
                        }
                        showAuthSheet = false
                        val pending = pendingCheckoutSubmission
                        if (pending != null) {
                            pendingCheckoutSubmission = null
                            val resolvedAddress = pending.first.ifBlank { address }
                            submitCartOrder(
                                resolvedAddress,
                                pending.second,
                                pending.third.first,
                                pending.third.second
                            )
                        } else {
                            coroutineScope.launch {
                                snackbarHostState.showSnackbar(
                                    context.getString(R.string.welcome_user_toast)
                                )
                            }
                        }
                    },
                    onOwnerAuthSuccess = { email, phone, shopName, area, shopCode ->
                        val effectiveShop = shopCode.trim().uppercase().ifBlank { snapshot.shop.code }
                        if (!effectiveShop.equals(snapshot.shop.code, ignoreCase = true)) {
                            repository.connectToShopByCode(effectiveShop)
                        }
                        repository.signUpOwner(email)
                        if (shopName.isNotBlank()) {
                            repository.setupShopWizard(
                                nameEn = shopName,
                                nameTa = shopName,
                                areasCsv = area.ifBlank { snapshot.shop.area.en },
                                address = snapshot.shop.address,
                                phone = phone
                            )
                        }
                        repository.setRole(UserRole.OWNER)
                        coroutineScope.launch {
                            repository.refreshFromServer(effectiveShop)
                        }
                        showAuthSheet = false
                        pendingCheckoutSubmission = null
                        navController.navigate(NeerRoutes.OWNER_DASHBOARD) {
                            popUpTo(0) { inclusive = true }
                            launchSingleTop = true
                        }
                        coroutineScope.launch {
                            snackbarHostState.showSnackbar(
                                context.getString(R.string.welcome_user_toast)
                            )
                        }
                    }
                )
            }
        }

        val pendingJoinCode = pendingDeepLinkShopCode
        if (pendingJoinCode != null) {
            AlertDialog(
                onDismissRequest = { pendingDeepLinkShopCode = null },
                title = { Text(text = stringResource(R.string.join_shop_title)) },
                text = { Text(text = "Connect storefront workspace to shop $pendingJoinCode?") },
                confirmButton = {
                    TextButton(
                        onClick = {
                            pendingDeepLinkShopCode = null
                            repository.connectToShopByCode(pendingJoinCode)
                            coroutineScope.launch {
                                snackbarHostState.showSnackbar(
                                    context.getString(R.string.shop_connected_toast, pendingJoinCode)
                                )
                            }
                        }
                    ) {
                        Text(text = stringResource(R.string.connect_cta))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { pendingDeepLinkShopCode = null }) {
                        Text(text = stringResource(android.R.string.cancel))
                    }
                }
            )
        }
    }
}

private fun startRouteForRole(role: UserRole): String = when (role) {
    UserRole.CUSTOMER -> NeerRoutes.CUSTOMER_HOME
    UserRole.OWNER -> NeerRoutes.OWNER_DASHBOARD
}

private fun tabsForRole(role: UserRole) = when (role) {
    UserRole.CUSTOMER -> listOf(
        Triple(NeerRoutes.CUSTOMER_HOME, R.string.nav_home, Icons.Outlined.Home),
        Triple(NeerRoutes.CUSTOMER_SHOP, R.string.nav_shop, Icons.Outlined.Storefront),
        Triple(NeerRoutes.CUSTOMER_ORDERS, R.string.nav_orders, Icons.AutoMirrored.Outlined.ReceiptLong),
        Triple(NeerRoutes.CUSTOMER_PROFILE, R.string.nav_profile, Icons.Outlined.Person)
    )

    UserRole.OWNER -> listOf(
        Triple(NeerRoutes.OWNER_DASHBOARD, R.string.nav_dashboard, Icons.Outlined.Dashboard),
        Triple(NeerRoutes.OWNER_ORDERS, R.string.nav_orders, Icons.AutoMirrored.Outlined.ReceiptLong),
        Triple(NeerRoutes.OWNER_CUSTOMERS, R.string.nav_customers, Icons.Outlined.People),
        Triple(NeerRoutes.OWNER_STOCK, R.string.nav_inventory, Icons.Outlined.Inventory2)
    )
}
