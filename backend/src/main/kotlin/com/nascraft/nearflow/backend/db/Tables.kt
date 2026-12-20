package com.nascraft.nearflow.backend.db

import org.jetbrains.exposed.sql.ReferenceOption
import org.jetbrains.exposed.sql.Table

object ShopsTable : Table("shops") {
    val id = varchar("id", 64)
    val code = varchar("code", 32).uniqueIndex()
    val nameEn = varchar("name_en", 160)
    val nameTa = varchar("name_ta", 160)
    val areaEn = varchar("area_en", 160)
    val areaTa = varchar("area_ta", 160)
    val address = text("address").default("")
    val phone = varchar("phone", 32).default("")
    val inviteLink = text("invite_link")
    val subscriptionPlanName = varchar("subscription_plan_name", 80).default("14-Day Free Trial")
    val trialDaysRemaining = integer("trial_days_remaining").default(14)
    val isReadOnly = bool("is_read_only").default(false)
    val isDemoDataEnabled = bool("is_demo_data_enabled").default(false)
    val ownerEmail = varchar("owner_email", 160).default("")
    val isOwnerSignedUp = bool("is_owner_signed_up").default(false)
    val deliveryAreasCsv = text("delivery_areas_csv").default("")
    val orderSeq = integer("order_seq").default(1001)
    override val primaryKey = PrimaryKey(id)
}

object StaffTable : Table("shop_staff") {
    val id = varchar("id", 64)
    val shopId = varchar("shop_id", 64).references(ShopsTable.id, onDelete = ReferenceOption.CASCADE).index()
    val name = varchar("name", 120)
    override val primaryKey = PrimaryKey(id)
}

object ShopMembershipsTable : Table("shop_memberships") {
    val id = varchar("id", 96)
    val shopId = varchar("shop_id", 64).references(ShopsTable.id, onDelete = ReferenceOption.CASCADE).index()
    val userId = varchar("user_id", 64).index()
    val phone = varchar("phone", 32)
    val role = varchar("role", 32)
    val createdAtMs = long("created_at_ms")
    override val primaryKey = PrimaryKey(id)

    init {
        uniqueIndex("uq_membership_shop_phone", shopId, phone)
    }
}

object CategoriesTable : Table("categories") {
    val id = varchar("id", 96)
    val externalId = varchar("external_id", 64)
    val shopId = varchar("shop_id", 64).references(ShopsTable.id, onDelete = ReferenceOption.CASCADE).index()
    val nameEn = varchar("name_en", 120)
    val nameTa = varchar("name_ta", 120)
    val artType = varchar("art_type", 32)
    override val primaryKey = PrimaryKey(id)
}

object ProductsTable : Table("products") {
    val id = varchar("id", 96)
    val externalId = varchar("external_id", 64)
    val shopId = varchar("shop_id", 64).references(ShopsTable.id, onDelete = ReferenceOption.CASCADE).index()
    val categoryId = varchar("category_id", 64)
    val nameEn = varchar("name_en", 160)
    val nameTa = varchar("name_ta", 160)
    val unitEn = varchar("unit_en", 64)
    val unitTa = varchar("unit_ta", 64)
    val priceInr = integer("price_inr")
    val isAvailable = bool("is_available").default(true)
    val stockCount = integer("stock_count").default(0)
    val reorderLevel = integer("reorder_level").default(10)
    val nearestExpiryDays = integer("nearest_expiry_days").nullable()
    override val primaryKey = PrimaryKey(id)
}

object InventoryBatchesTable : Table("inventory_batches") {
    val id = varchar("id", 64)
    val shopId = varchar("shop_id", 64).references(ShopsTable.id, onDelete = ReferenceOption.CASCADE).index()
    val productId = varchar("product_id", 64)
    val batchCode = varchar("batch_code", 64)
    val quantity = integer("quantity")
    val expiryDateLabel = varchar("expiry_date_label", 64)
    val daysToExpiry = integer("days_to_expiry")
    override val primaryKey = PrimaryKey(id)
}

object ConsumablesTable : Table("consumables") {
    val id = varchar("id", 96)
    val externalId = varchar("external_id", 64)
    val shopId = varchar("shop_id", 64).references(ShopsTable.id, onDelete = ReferenceOption.CASCADE).index()
    val nameEn = varchar("name_en", 120)
    val nameTa = varchar("name_ta", 120)
    val quantity = integer("quantity").default(0)
    val unitEn = varchar("unit_en", 64)
    val unitTa = varchar("unit_ta", 64)
    val reorderLevel = integer("reorder_level").default(50)
    override val primaryKey = PrimaryKey(id)
}

object CustomersTable : Table("customers") {
    val id = varchar("id", 96)
    val externalId = varchar("external_id", 64)
    val shopId = varchar("shop_id", 64).references(ShopsTable.id, onDelete = ReferenceOption.CASCADE).index()
    val userId = varchar("user_id", 64).nullable().index()
    val name = varchar("name", 160).default("")
    val phone = varchar("phone", 32).default("")
    val areaEn = varchar("area_en", 120).default("")
    val areaTa = varchar("area_ta", 120).default("")
    val address = text("address").default("")
    val outstandingBalanceInr = integer("outstanding_balance_inr").default(0)
    val emptyCansHeld = integer("empty_cans_held").default(0)
    val emptyCansReturnedTotal = integer("empty_cans_returned_total").default(0)
    val depositPerCanInr = integer("deposit_per_can_inr").default(150)
    val cansThisMonth = integer("cans_this_month").default(0)
    val isPhoneVerified = bool("is_phone_verified").default(false)
    val notificationsEnabled = bool("notifications_enabled").default(true)
    val isInactive = bool("is_inactive").default(false)
    override val primaryKey = PrimaryKey(id)
}

object OrdersTable : Table("orders") {
    val id = varchar("id", 64)
    val shopId = varchar("shop_id", 64).references(ShopsTable.id, onDelete = ReferenceOption.CASCADE).index()
    val orderNumber = varchar("order_number", 32)
    val customerId = varchar("customer_id", 64)
    val customerName = varchar("customer_name", 160)
    val customerPhone = varchar("customer_phone", 32)
    val areaEn = varchar("area_en", 120)
    val areaTa = varchar("area_ta", 120)
    val address = text("address")
    val totalInr = integer("total_inr")
    val status = varchar("status", 32)
    val paymentMode = varchar("payment_mode", 32)
    val slotEn = varchar("slot_en", 64)
    val slotTa = varchar("slot_ta", 64)
    val createdAtLabel = varchar("created_at_label", 64)
    val assignedToName = varchar("assigned_to_name", 120).nullable()
    val emptyCansReturned = integer("empty_cans_returned").default(0)
    val cashCollectedInr = integer("cash_collected_inr").default(0)
    val rating = integer("rating").nullable()
    val createdSeq = long("created_seq").index()
    override val primaryKey = PrimaryKey(id)
}

object OrderItemsTable : Table("order_items") {
    val id = varchar("id", 64)
    val orderId = varchar("order_id", 64).references(OrdersTable.id, onDelete = ReferenceOption.CASCADE).index()
    val productId = varchar("product_id", 64)
    val productNameEn = varchar("product_name_en", 160)
    val productNameTa = varchar("product_name_ta", 160)
    val unitPriceInr = integer("unit_price_inr")
    val quantity = integer("quantity")
    override val primaryKey = PrimaryKey(id)
}

object RecurringPlansTable : Table("recurring_plans") {
    val id = varchar("id", 64)
    val shopId = varchar("shop_id", 64).references(ShopsTable.id, onDelete = ReferenceOption.CASCADE).index()
    val customerId = varchar("customer_id", 64)
    val productId = varchar("product_id", 64)
    val productNameEn = varchar("product_name_en", 160)
    val productNameTa = varchar("product_name_ta", 160)
    val quantity = integer("quantity")
    val dayEn = varchar("day_en", 64)
    val dayTa = varchar("day_ta", 64)
    val slotEn = varchar("slot_en", 64)
    val slotTa = varchar("slot_ta", 64)
    val scheduleEn = varchar("schedule_en", 160)
    val scheduleTa = varchar("schedule_ta", 160)
    val nextDeliveryEn = varchar("next_delivery_en", 120)
    val nextDeliveryTa = varchar("next_delivery_ta", 120)
    val isPaused = bool("is_paused").default(false)
    val pausedUntilLabel = varchar("paused_until_label", 64).nullable()
    val skippedNext = bool("skipped_next").default(false)
    override val primaryKey = PrimaryKey(id)
}

object LedgerEntriesTable : Table("ledger_entries") {
    val id = varchar("id", 64)
    val shopId = varchar("shop_id", 64).references(ShopsTable.id, onDelete = ReferenceOption.CASCADE).index()
    val customerId = varchar("customer_id", 64)
    val dateLabel = varchar("date_label", 64)
    val descEn = varchar("desc_en", 200)
    val descTa = varchar("desc_ta", 200)
    val amountInr = integer("amount_inr")
    val entryType = varchar("entry_type", 32)
    val paymentChannel = varchar("payment_channel", 32).nullable()
    val createdSeq = long("created_seq").index()
    override val primaryKey = PrimaryKey(id)
}

object ExpensesTable : Table("expenses") {
    val id = varchar("id", 64)
    val shopId = varchar("shop_id", 64).references(ShopsTable.id, onDelete = ReferenceOption.CASCADE).index()
    val catEn = varchar("cat_en", 120)
    val catTa = varchar("cat_ta", 120)
    val amountInr = integer("amount_inr")
    val dateLabel = varchar("date_label", 64)
    val note = text("note").default("")
    override val primaryKey = PrimaryKey(id)
}

object OnboardingStepsTable : Table("onboarding_steps") {
    val id = varchar("id", 96)
    val externalId = varchar("external_id", 32)
    val shopId = varchar("shop_id", 64).references(ShopsTable.id, onDelete = ReferenceOption.CASCADE).index()
    val titleEn = varchar("title_en", 160)
    val titleTa = varchar("title_ta", 160)
    val isDone = bool("is_done").default(false)
    override val primaryKey = PrimaryKey(id)
}

object OtpChallengesTable : Table("otp_challenges") {
    val phone = varchar("phone", 32)
    val shopCode = varchar("shop_code", 32)
    val otpHash = varchar("otp_hash", 64)
    val expiresAtMs = long("expires_at_ms")
    val wrongAttempts = integer("wrong_attempts").default(0)
    override val primaryKey = PrimaryKey(phone)
}

object RefreshTokensTable : Table("refresh_tokens") {
    val tokenHash = varchar("token_hash", 64)
    val familyId = varchar("family_id", 64).index()
    val userId = varchar("user_id", 64).index()
    val shopId = varchar("shop_id", 64)
    val role = varchar("role", 32)
    val deviceId = varchar("device_id", 128)
    val expiresAtMs = long("expires_at_ms")
    val isUsed = bool("is_used").default(false)
    val isRevoked = bool("is_revoked").default(false)
    override val primaryKey = PrimaryKey(tokenHash)
}

object RevokedSessionsTable : Table("revoked_sessions") {
    val familyId = varchar("family_id", 64)
    val userId = varchar("user_id", 64).index()
    val revokedAtMs = long("revoked_at_ms")
    override val primaryKey = PrimaryKey(familyId)
}

object PaymentTransactionsTable : Table("payment_transactions") {
    val txId = varchar("tx_id", 64)
    val shopId = varchar("shop_id", 64).references(ShopsTable.id, onDelete = ReferenceOption.CASCADE).index()
    val userId = varchar("user_id", 64)
    val merchantId = varchar("merchant_id", 64)
    val razorpayOrderId = varchar("razorpay_order_id", 80).uniqueIndex()
    val razorpayPaymentId = varchar("razorpay_payment_id", 80).nullable().uniqueIndex()
    val razorpaySignature = varchar("razorpay_signature", 128).nullable()
    val tokenId = varchar("token_id", 80).nullable()
    val planId = varchar("plan_id", 32)
    val isAnnual = bool("is_annual").default(false)
    val expectedAmountPaise = long("expected_amount_paise")
    val currency = varchar("currency", 8).default("INR")
    val status = varchar("status", 24).default("CREATED")
    val idempotencyKey = varchar("idempotency_key", 128)
    val createdAtMs = long("created_at_ms")
    override val primaryKey = PrimaryKey(txId)
}

object PaymentIdempotencyKeysTable : Table("payment_idempotency_keys") {
    val idempotencyKey = varchar("idempotency_key", 128)
    val userId = varchar("user_id", 64)
    val endpoint = varchar("endpoint", 96)
    val requestHash = varchar("request_hash", 64)
    val responseStatus = integer("response_status")
    val responseBody = text("response_body")
    val createdAtMs = long("created_at_ms")
    val expiresAtMs = long("expires_at_ms")
    override val primaryKey = PrimaryKey(idempotencyKey, userId, endpoint)
}

object ProcessedWebhookEventsTable : Table("processed_webhook_events") {
    val eventId = varchar("event_id", 128)
    val eventType = varchar("event_type", 64)
    val processedAtMs = long("processed_at_ms")
    override val primaryKey = PrimaryKey(eventId)
}
