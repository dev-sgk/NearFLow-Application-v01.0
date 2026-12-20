package com.nascraft.neerflow

import com.nascraft.neerflow.data.model.AppLanguage
import com.nascraft.neerflow.data.model.BilingualText
import com.nascraft.neerflow.data.model.OrderItem
import com.nascraft.neerflow.data.model.OrderStatus
import com.nascraft.neerflow.data.model.PaymentMode
import com.nascraft.neerflow.data.sample.SampleNeerFlowRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SampleRepositoryTest {

    @Test
    fun freshStartHasZeroFakeOrdersAndBalances() {
        val repo = SampleNeerFlowRepository()
        val snap = repo.snapshot.value
        val customer = snap.customers.first()

        assertFalse(snap.isDemoDataEnabled)
        assertTrue(snap.orders.isEmpty())
        assertTrue(snap.recurringPlans.isEmpty())
        assertEquals("", customer.name)
        assertEquals(0, customer.cansThisMonth)
        assertEquals(0, customer.outstandingBalanceInr)
        assertEquals(0, customer.emptyCansHeld)
    }

    @Test
    fun bilingualTextFallsBackWhenOneLanguageIsBlank() {
        val onlyEn = BilingualText(en = "20L Can", ta = "")
        val onlyTa = BilingualText(en = "", ta = "20லி கேன்")

        assertEquals("20L Can", onlyEn.resolve(AppLanguage.TAMIL))
        assertEquals("20லி கேன்", onlyTa.resolve(AppLanguage.ENGLISH))
    }

    @Test
    fun placeOrderAndMarkDeliveredUpdatesStockBalanceAndEmptyCans() {
        val repo = SampleNeerFlowRepository()
        val initial = repo.snapshot.value
        val canProduct = initial.products.first { it.id == "prod_20l_can" }
        val customer = initial.customers.first()

        val placed = repo.placeOrder(
            customerId = customer.id,
            items = listOf(OrderItem(canProduct.id, canProduct.name, canProduct.priceInr, 4)),
            paymentMode = PaymentMode.CASH_ON_DELIVERY,
            slotEn = "Evening 5-7 PM",
            slotTa = "மாலை 5-7 மணி"
        )
        assertEquals(OrderStatus.PLACED, placed.status)
        assertEquals(160, placed.totalInr)
        assertEquals(4, repo.snapshot.value.customers.first().cansThisMonth)

        repo.markDelivered(
            orderId = placed.id,
            emptyCansReturned = 2,
            cashCollectedInr = 100
        )

        val updated = repo.snapshot.value
        val updatedProduct = updated.products.first { it.id == canProduct.id }
        val updatedCustomer = updated.customers.first()
        val updatedOrder = updated.orders.first { it.id == placed.id }

        assertEquals(OrderStatus.DELIVERED, updatedOrder.status)
        assertEquals(canProduct.stockCount - 4, updatedProduct.stockCount)
        assertEquals(2, updatedCustomer.emptyCansHeld)
        assertEquals(60, updatedCustomer.outstandingBalanceInr)
    }

    @Test
    fun createRecurringPlanAndToggleDemoDataWorkCleanly() {
        val repo = SampleNeerFlowRepository()
        val canProduct = repo.snapshot.value.products.first { it.id == "prod_20l_can" }
        val customerId = repo.snapshot.value.activeCustomerId

        repo.createRecurringPlan(customerId, canProduct, 5)
        assertEquals(1, repo.snapshot.value.recurringPlans.size)
        assertFalse(repo.snapshot.value.recurringPlans.first().isPaused)

        repo.toggleRecurringPause(repo.snapshot.value.recurringPlans.first().id)
        assertTrue(repo.snapshot.value.recurringPlans.first().isPaused)

        repo.setDemoDataEnabled(true)
        assertTrue(repo.snapshot.value.isDemoDataEnabled)
        assertTrue(repo.snapshot.value.orders.isNotEmpty())

        repo.setDemoDataEnabled(false)
        assertFalse(repo.snapshot.value.isDemoDataEnabled)
        assertTrue(repo.snapshot.value.orders.isEmpty())
    }

    @Test
    fun creditOrderCancelRateAndDeliveryAddressWork() {
        val repo = SampleNeerFlowRepository()
        val prod = repo.snapshot.value.products.first { it.id == "prod_20l_can" }
        val custId = repo.snapshot.value.activeCustomerId

        val order1 = repo.placeOrder(
            customerId = custId,
            items = listOf(OrderItem(prod.id, prod.name, prod.priceInr, 2)),
            paymentMode = PaymentMode.MONTH_END_CREDIT,
            slotEn = "Morning 7–9 AM",
            slotTa = "காலை 7–9 மணி",
            deliveryAddress = "42 Gandhi Rd"
        )
        assertEquals(80, repo.snapshot.value.customers.first().outstandingBalanceInr)
        assertEquals("42 Gandhi Rd", repo.snapshot.value.customers.first().address)

        repo.cancelOrder(order1.id)
        assertEquals(OrderStatus.CANCELLED, repo.snapshot.value.orders.first { it.id == order1.id }.status)
        assertEquals(0, repo.snapshot.value.customers.first().outstandingBalanceInr)

        val order2 = repo.placeOrder(
            customerId = custId,
            items = listOf(OrderItem(prod.id, prod.name, prod.priceInr, 1)),
            paymentMode = PaymentMode.CASH_ON_DELIVERY,
            slotEn = "Morning 9–11 AM",
            slotTa = "காலை 9–11 மணி"
        )
        repo.markDelivered(order2.id, emptyCansReturned = 1, cashCollectedInr = 40)
        repo.rateOrder(order2.id, 5)

        val updatedOrder2 = repo.snapshot.value.orders.first { it.id == order2.id }
        val updatedCust = repo.snapshot.value.customers.first()
        assertEquals(5, updatedOrder2.rating)
        assertEquals(1, updatedCust.emptyCansReturnedTotal)
    }

    @Test
    fun recurringCrudSkipPauseDeleteAndProfileShopConnectWork() {
        val repo = SampleNeerFlowRepository()
        val prod = repo.snapshot.value.products.first { it.id == "prod_20l_can" }
        val custId = repo.snapshot.value.activeCustomerId

        repo.saveRecurringPlan(
            planId = null,
            customerId = custId,
            product = prod,
            quantity = 3,
            dayEn = "Every Wednesday",
            dayTa = "ஒவ்வொரு புதன்",
            slotEn = "Morning 9–11 AM",
            slotTa = "காலை 9–11 மணி"
        )
        val created = repo.snapshot.value.recurringPlans.first()
        assertEquals(3, created.quantity)
        assertEquals("Every Wednesday", created.dayLabel.en)

        repo.saveRecurringPlan(
            planId = created.id,
            customerId = custId,
            product = prod,
            quantity = 6,
            dayEn = "Every Saturday",
            dayTa = "ஒவ்வொரு சனி",
            slotEn = "Evening 5–7 PM",
            slotTa = "மாலை 5–7 மணி"
        )
        assertEquals(6, repo.snapshot.value.recurringPlans.first().quantity)

        repo.skipNextRecurring(created.id)
        assertTrue(repo.snapshot.value.recurringPlans.first().skippedNext)

        repo.pauseRecurringForDays(created.id, 7)
        assertTrue(repo.snapshot.value.recurringPlans.first().isPaused)
        assertEquals("7 days", repo.snapshot.value.recurringPlans.first().pausedUntilLabel)

        repo.cancelRecurringPlan(created.id)
        assertTrue(repo.snapshot.value.recurringPlans.isEmpty())

        repo.updateCustomerProfile(custId, "Karthik", "9876543210", "12 Anna Salai", isPhoneVerified = true)
        repo.setCustomerNotifications(custId, false)
        repo.connectToShopByCode("MAHA99")

        val cust = repo.snapshot.value.customers.first()
        assertEquals("Karthik", cust.name)
        assertTrue(cust.isPhoneVerified)
        assertFalse(cust.notificationsEnabled)
        assertEquals("MAHA99", repo.snapshot.value.shop.code)
    }

    @Test
    fun phase4OfflineDeliverySyncAndOwnerOperationsWork() {
        val repo = SampleNeerFlowRepository()
        val prod = repo.snapshot.value.products.first { it.id == "prod_20l_can" }

        // Owner adds a new customer & places order
        val addedCust = repo.addCustomer(
            name = "Sundar",
            phone = "9940011223",
            areaEn = "Velachery",
            address = "7 Park St",
            initialEmptyCans = 1
        )
        assertEquals(2, repo.snapshot.value.customers.size)
        assertTrue(repo.snapshot.value.onboardingSteps.first { it.id == "step_cust" }.isDone)

        val order = repo.placeOrder(
            customerId = addedCust.id,
            items = listOf(OrderItem(prod.id, prod.name, prod.priceInr, 3)),
            paymentMode = PaymentMode.MONTH_END_CREDIT,
            slotEn = "Morning 7–9 AM",
            slotTa = "காலை 7–9 மணி"
        )

        // Owner confirms & assigns partner
        repo.addStaffMember("Arun")
        assertTrue("Arun" in repo.snapshot.value.staffMembers)
        repo.updateOrderStatus(order.id, OrderStatus.OUT_FOR_DELIVERY, "Arun")
        assertEquals("Arun", repo.snapshot.value.orders.first { it.id == order.id }.assignedToName)

        // Delivery marks delivered in offline simulation mode -> queues, then syncs
        repo.setDeliveryOfflineMode(true)
        repo.completeDelivery(order.id, emptyCansReturned = 2, cashCollectedInr = 0)
        assertEquals(1, repo.snapshot.value.pendingOfflineDeliveries.size)
        assertEquals(OrderStatus.OUT_FOR_DELIVERY, repo.snapshot.value.orders.first { it.id == order.id }.status)

        repo.syncOfflineDeliveries()
        assertTrue(repo.snapshot.value.pendingOfflineDeliveries.isEmpty())
        assertEquals(OrderStatus.DELIVERED, repo.snapshot.value.orders.first { it.id == order.id }.status)

        val updatedCust = repo.snapshot.value.customers.first { it.id == addedCust.id }
        // 1 initial + 3 delivered - 2 returned = 2
        assertEquals(2, updatedCust.emptyCansHeld)
        assertEquals(120, updatedCust.outstandingBalanceInr)

        // Owner records partial UPI payment & adds batch + expense
        repo.recordCustomerPayment(addedCust.id, 100, "UPI")
        assertEquals(20, repo.snapshot.value.customers.first { it.id == addedCust.id }.outstandingBalanceInr)

        repo.addInventoryBatch(prod.id, "RO-DEC-01", 40, "31 Dec 2026", 12)
        assertEquals(prod.stockCount - 3 + 40, repo.snapshot.value.products.first { it.id == prod.id }.stockCount)
        assertTrue(repo.snapshot.value.products.first { it.id == prod.id }.isExpiringSoon)

        repo.addExpense("Can Washing", "கேன் சுத்தம்", 250, "Plant maintenance")
        assertEquals(1, repo.snapshot.value.expenses.size)
    }

    @Test
    fun phase5OnboardingWizardReadOnlyAndUpgradeWork() {
        val repo = SampleNeerFlowRepository()

        repo.signUpOwner("owner@nearflow.app")
        assertTrue(repo.snapshot.value.isOwnerSignedUp)
        assertEquals("owner@nearflow.app", repo.snapshot.value.ownerEmail)

        repo.setupShopWizard(
            nameEn = "Kaveri Aqua",
            nameTa = "காவேரி அக்வா",
            areasCsv = "Adyar, Besant Nagar",
            address = "10 Beach Rd",
            phone = "9840012345"
        )
        assertEquals("Kaveri Aqua", repo.snapshot.value.shop.name.en)
        assertEquals(listOf("Adyar", "Besant Nagar"), repo.snapshot.value.deliveryAreas)
        assertTrue(repo.snapshot.value.onboardingSteps.first { it.id == "step_prod" }.isDone)

        repo.setReadOnlyMode(true)
        assertTrue(repo.snapshot.value.shop.isReadOnly)

        repo.upgradeSubscription("growth", isAnnual = true)
        assertFalse(repo.snapshot.value.shop.isReadOnly)
        assertEquals(365, repo.snapshot.value.shop.trialDaysRemaining)
        assertEquals("Growth Annual", repo.snapshot.value.shop.subscriptionPlanName)
    }
}
