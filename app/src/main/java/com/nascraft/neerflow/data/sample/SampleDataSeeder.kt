package com.nascraft.neerflow.data.sample

import com.nascraft.neerflow.data.model.AppLanguage
import com.nascraft.neerflow.data.model.BilingualText
import com.nascraft.neerflow.data.model.Category
import com.nascraft.neerflow.data.model.CategoryArtType
import com.nascraft.neerflow.data.model.ConsumableItem
import com.nascraft.neerflow.data.model.Customer
import com.nascraft.neerflow.data.model.ExpenseEntry
import com.nascraft.neerflow.data.model.InventoryBatch
import com.nascraft.neerflow.data.model.LedgerEntry
import com.nascraft.neerflow.data.model.LedgerEntryType
import com.nascraft.neerflow.data.model.OnboardingStep
import com.nascraft.neerflow.data.model.Order
import com.nascraft.neerflow.data.model.OrderItem
import com.nascraft.neerflow.data.model.OrderStatus
import com.nascraft.neerflow.data.model.PaymentMode
import com.nascraft.neerflow.data.model.Product
import com.nascraft.neerflow.data.model.RecurringPlan
import com.nascraft.neerflow.data.model.Shop
import com.nascraft.neerflow.data.model.SubscriptionPlanTier
import com.nascraft.neerflow.data.model.UserRole
import com.nascraft.neerflow.data.repository.ShopSnapshot

object SampleDataSeeder {

    private val defaultCategories = listOf(
        Category("cat_cans", BilingualText("Water Cans", "தண்ணீர் கேன்கள்"), CategoryArtType.WATER_CANS),
        Category("cat_rice", BilingualText("Rice", "அரிசி"), CategoryArtType.RICE),
        Category("cat_dal", BilingualText("Dal", "பருப்பு"), CategoryArtType.DAL),
        Category("cat_others", BilingualText("Others", "மற்றவை"), CategoryArtType.OTHERS)
    )

    private val defaultProducts = listOf(
        Product(
            id = "prod_20l_can",
            categoryId = "cat_cans",
            name = BilingualText("20L RO Water Can", "20 லிட்டர் RO தண்ணீர் கேன்"),
            unit = BilingualText("20L Can", "20லி கேன்"),
            priceInr = 40,
            isAvailable = true,
            stockCount = 100,
            reorderLevel = 25,
            nearestExpiryDays = 30
        ),
        Product(
            id = "prod_10l_can",
            categoryId = "cat_cans",
            name = BilingualText("10L Drinking Can", "10 லிட்டர் குடிநீர் கேன்"),
            unit = BilingualText("10L Can", "10லி கேன்"),
            priceInr = 25,
            isAvailable = true,
            stockCount = 60,
            reorderLevel = 20,
            nearestExpiryDays = 30
        ),
        Product(
            id = "prod_ponni_rice",
            categoryId = "cat_rice",
            name = BilingualText("Ponni Boiled Rice", "பொன்னி புழுங்கல் அரிசி"),
            unit = BilingualText("25 kg Bag", "25 கிலோ மூட்டை"),
            priceInr = 1450,
            isAvailable = true,
            stockCount = 20,
            reorderLevel = 8,
            nearestExpiryDays = 90
        ),
        Product(
            id = "prod_toor_dal",
            categoryId = "cat_dal",
            name = BilingualText("Premium Toor Dal", "துவரம் பருப்பு"),
            unit = BilingualText("5 kg Jar", "5 கிலோ ஜாடி"),
            priceInr = 780,
            isAvailable = true,
            stockCount = 15,
            reorderLevel = 5,
            nearestExpiryDays = 60
        ),
        Product(
            id = "prod_gingelly_oil",
            categoryId = "cat_others",
            name = BilingualText("Cold-Pressed Gingelly Oil", "மரசெக்கு நல்லெண்ணெய்"),
            unit = BilingualText("1L Bottle", "1லி பாட்டில்"),
            priceInr = 390,
            isAvailable = true,
            stockCount = 15,
            reorderLevel = 5,
            nearestExpiryDays = 60
        )
    )

    private val defaultPlans = listOf(
        SubscriptionPlanTier(
            id = "starter",
            name = BilingualText("Starter", "ஸ்டார்ட்டர்"),
            monthlyPriceInr = 499,
            annualPriceInr = 4990,
            customerLimitLabel = BilingualText("Up to 100 customers", "100 வாடிக்கையாளர்கள் வரை"),
            staffLimitLabel = BilingualText("1 staff account", "1 பணியாளர் கணக்கு"),
            highlights = listOf(
                BilingualText("Customer ordering & ledger", "ஆர்டர் & கணக்குப் புத்தகம்"),
                BilingualText("Empty can & stock tracking", "காலி கேன் & சரக்கு கணக்கு")
            )
        ),
        SubscriptionPlanTier(
            id = "growth",
            name = BilingualText("Growth", "குரோத்"),
            monthlyPriceInr = 999,
            annualPriceInr = 9990,
            customerLimitLabel = BilingualText("Up to 500 customers", "500 வாடிக்கையாளர்கள் வரை"),
            staffLimitLabel = BilingualText("5 staff accounts", "5 பணியாளர் கணக்குகள்"),
            highlights = listOf(
                BilingualText("WhatsApp bills & reminders", "வாட்ஸ்அப் பில் & நினைவூட்டல்"),
                BilingualText("Revenue & profit reports", "வருமானம் & லாப அறிக்கைகள்")
            ),
            isPopular = true
        ),
        SubscriptionPlanTier(
            id = "pro",
            name = BilingualText("Pro", "புரோ"),
            monthlyPriceInr = 1999,
            annualPriceInr = 19990,
            customerLimitLabel = BilingualText("Unlimited customers", "வரம்பற்ற வாடிக்கையாளர்கள்"),
            staffLimitLabel = BilingualText("Multi-branch & priority support", "பல கிளைகள் & முன்னுரிமை உதவி"),
            highlights = listOf(
                BilingualText("Weekly demand forecast", "வாராந்திர தேவை கணிப்பு"),
                BilingualText("Dedicated onboarding help", "நேரடி அமைப்பு உதவி")
            )
        )
    )

    /**
     * Clean fresh starting state with zero fake orders, balances, or hardcoded names.
     */
    fun createFreshSnapshot(
        initialLanguage: AppLanguage = AppLanguage.ENGLISH,
        activeRole: UserRole = UserRole.CUSTOMER
    ): ShopSnapshot {
        val shop = Shop(
            id = "shop_default",
            code = "NEARFLOW",
            name = BilingualText("Your Needs. Our Flow.", "உங்கள் தேவை. எங்கள் சேவை."),
            area = BilingualText("Chennai", "சென்னை"),
            address = "",
            phone = "",
            inviteLink = "https://nearflow.app/join/NEARFLOW",
            subscriptionPlanName = "14-Day Free Trial",
            trialDaysRemaining = 14,
            isReadOnly = false
        )

        val realCustomer = Customer(
            id = "cust_me",
            name = "",
            phone = "",
            area = BilingualText("", ""),
            address = "",
            outstandingBalanceInr = 0,
            emptyCansHeld = 0,
            depositPerCanInr = 0,
            cansThisMonth = 0
        )

        val steps = listOf(
            OnboardingStep("step_prod", BilingualText("Add your first product", "முதல் பொருளைச் சேர்க்கவும்"), false),
            OnboardingStep("step_cust", BilingualText("Add or invite a customer", "வாடிக்கையாளரைச் சேர்க்கவும்"), false),
            OnboardingStep("step_ord", BilingualText("Complete your first order", "முதல் ஆர்டரை முடிக்கவும்"), false)
        )

        return ShopSnapshot(
            shop = shop,
            activeRole = activeRole,
            activeCustomerId = realCustomer.id,
            language = initialLanguage,
            isDemoDataEnabled = false,
            categories = defaultCategories,
            products = defaultProducts,
            batches = emptyList(),
            consumables = emptyList(),
            customers = listOf(realCustomer),
            orders = emptyList(),
            recurringPlans = emptyList(),
            ledgerEntries = emptyList(),
            expenses = emptyList(),
            subscriptionPlans = defaultPlans,
            onboardingSteps = steps
        )
    }

    /**
     * Optional populated demo snapshot (PRD AU-5) for exploring multi-customer/order flows.
     */
    fun createDemoSnapshot(
        initialLanguage: AppLanguage = AppLanguage.ENGLISH,
        activeRole: UserRole = UserRole.CUSTOMER
    ): ShopSnapshot {
        val shop = Shop(
            id = "shop_mahesh",
            code = "MAHESH20",
            name = BilingualText("Mahesh Water Supply", "மகேஷ் வாட்டர் சப்ளை"),
            area = BilingualText("Anna Nagar, Chennai", "அண்ணா நகர், சென்னை"),
            address = "14, 2nd Avenue, Anna Nagar East, Chennai 600102",
            phone = "+91 98401 22310",
            inviteLink = "https://nearflow.app/join/MAHESH20",
            subscriptionPlanName = "Growth Trial",
            trialDaysRemaining = 11,
            isReadOnly = false
        )

        val batches = listOf(
            InventoryBatch("b1", "prod_20l_can", "RO-NOV-28A", 100, "26 Dec 2026", 25),
            InventoryBatch("b2", "prod_10l_can", "RO-NOV-19B", 60, "11 Dec 2026", 10)
        )

        val consumables = listOf(
            ConsumableItem("con_cap", BilingualText("20L Blue Caps", "20லி நீல மூடிகள்"), 420, BilingualText("pcs", "எண்ணிக்கை"), 150),
            ConsumableItem("con_seal", BilingualText("Shrink Neck Seals", "சீல் ஸ்டிக்கர்"), 180, BilingualText("pcs", "எண்ணிக்கை"), 200)
        )

        val customers = listOf(
            Customer(
                id = "cust_demo_1",
                name = "Karthik Raman",
                phone = "+91 98412 55011",
                area = BilingualText("Anna Nagar West", "அண்ணா நகர் மேற்கு"),
                address = "Flat 3B, Lotus Apartments, Anna Nagar West",
                outstandingBalanceInr = 680,
                emptyCansHeld = 4,
                depositPerCanInr = 150,
                cansThisMonth = 18
            ),
            Customer(
                id = "cust_demo_2",
                name = "Priya Sundar",
                phone = "+91 98407 88920",
                area = BilingualText("Adyar", "அடையாறு"),
                address = "22, Gandhi Nagar 3rd Main Rd, Adyar",
                outstandingBalanceInr = 1120,
                emptyCansHeld = 6,
                depositPerCanInr = 150,
                cansThisMonth = 24
            )
        )

        val orders = listOf(
            Order(
                id = "ord_demo_1",
                orderNumber = "#NF-1042",
                customerId = "cust_demo_1",
                customerName = "Karthik Raman",
                customerPhone = "+91 98412 55011",
                area = BilingualText("Anna Nagar West", "அண்ணா நகர் மேற்கு"),
                address = "Flat 3B, Lotus Apartments, Anna Nagar West",
                items = listOf(OrderItem("prod_20l_can", defaultProducts[0].name, 40, 5)),
                totalInr = 200,
                status = OrderStatus.OUT_FOR_DELIVERY,
                paymentMode = PaymentMode.MONTH_END_CREDIT,
                slotLabel = BilingualText("Morning 7–9 AM", "காலை 7–9 மணி"),
                createdAtLabel = "Today, 6:45 AM",
                assignedToName = "Murugan"
            )
        )

        val recurringPlans = listOf(
            RecurringPlan(
                id = "rec_demo_1",
                customerId = "cust_demo_1",
                productId = "prod_20l_can",
                productName = defaultProducts[0].name,
                quantity = 5,
                scheduleLabel = BilingualText("5 cans every Monday", "திங்கள் தோறும் 5 கேன்கள்"),
                nextDeliveryLabel = BilingualText("Mon, 7–9 AM", "திங்கள், காலை 7–9")
            )
        )

        val ledger = listOf(
            LedgerEntry("led_1", "cust_demo_1", "24 Nov", BilingualText("5 × 20L RO Water Can", "5 × 20லி RO கேன்"), 200, LedgerEntryType.BILL),
            LedgerEntry("led_2", "cust_demo_1", "10 Nov", BilingualText("Payment received (Cash)", "பணம் பெறப்பட்டது (ரொக்கம்)"), -400, LedgerEntryType.PAYMENT, "Cash")
        )

        val expenses = listOf(
            ExpenseEntry("exp_1", BilingualText("Delivery Fuel", "டெலிவரி பெட்ரோல்"), 450, "Today", "Route delivery")
        )

        val steps = listOf(
            OnboardingStep("step_prod", BilingualText("Add your first product", "முதல் பொருளைச் சேர்க்கவும்"), true),
            OnboardingStep("step_cust", BilingualText("Add or invite a customer", "வாடிக்கையாளரைச் சேர்க்கவும்"), true),
            OnboardingStep("step_ord", BilingualText("Complete your first order", "முதல் ஆர்டரை முடிக்கவும்"), true)
        )

        return ShopSnapshot(
            shop = shop,
            activeRole = activeRole,
            activeCustomerId = "cust_demo_1",
            language = initialLanguage,
            isDemoDataEnabled = true,
            categories = defaultCategories,
            products = defaultProducts,
            batches = batches,
            consumables = consumables,
            customers = customers,
            orders = orders,
            recurringPlans = recurringPlans,
            ledgerEntries = ledger,
            expenses = expenses,
            subscriptionPlans = defaultPlans,
            onboardingSteps = steps
        )
    }
}
