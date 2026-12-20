package com.nascraft.nearflow.backend.db

import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import org.jetbrains.exposed.sql.Database
import org.jetbrains.exposed.sql.SchemaUtils
import org.jetbrains.exposed.sql.transactions.TransactionManager
import org.jetbrains.exposed.sql.transactions.transaction

object DatabaseFactory {

    private const val DEFAULT_DEV_DB_PASSWORD = "nearflow_dev_password"

    /**
     * Connects to PostgreSQL when DATABASE_URL is provided (e.g. Docker Compose / Cloud),
     * or falls back cleanly to H2 PostgreSQL compatibility mode for local dev and tests.
     * In production (`NEARFLOW_ENV=production`), fails closed if PostgreSQL URL, non-default
     * credentials, or TLS (`sslmode`) are missing.
     */
    fun init(
        jdbcUrl: String = System.getenv("DATABASE_URL")
            ?: "jdbc:h2:mem:nearflow;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
        username: String = System.getenv("DATABASE_USER") ?: "nearflow",
        password: String = System.getenv("DATABASE_PASSWORD") ?: DEFAULT_DEV_DB_PASSWORD,
        isProduction: Boolean = System.getenv("NEARFLOW_ENV").equals("production", ignoreCase = true)
    ): String {
        val isPostgres = jdbcUrl.startsWith("jdbc:postgresql:")
        if (isProduction) {
            require(isPostgres) { "Production mode requires a jdbc:postgresql: DATABASE_URL" }
            require(password.isNotBlank() && password != DEFAULT_DEV_DB_PASSWORD) {
                "Production mode requires a non-default DATABASE_PASSWORD"
            }
            val lowerUrl = jdbcUrl.lowercase()
            val isLoopback = lowerUrl.contains("//localhost") || lowerUrl.contains("//127.0.0.1")
            if (!isLoopback) {
                require("sslmode=require" in lowerUrl || "sslmode=verify-full" in lowerUrl || "sslmode=verify-ca" in lowerUrl) {
                    "Non-local PostgreSQL connections in production must enforce SSL (sslmode=require/verify-ca/verify-full)"
                }
            }
        }

        val db = if (isPostgres) {
            val config = HikariConfig().apply {
                this.jdbcUrl = jdbcUrl
                this.driverClassName = "org.postgresql.Driver"
                this.username = username
                this.password = password
                maximumPoolSize = System.getenv("DB_MAX_POOL_SIZE")?.toIntOrNull()?.coerceIn(5, 50) ?: 15
                minimumIdle = 2
                connectionTimeout = 5_000L
                idleTimeout = 60_000L
                leakDetectionThreshold = 10_000L
                isAutoCommit = false
                transactionIsolation = "TRANSACTION_REPEATABLE_READ"
                validate()
            }
            Database.connect(HikariDataSource(config))
        } else {
            val h2Pool = HikariConfig().apply {
                this.jdbcUrl = jdbcUrl
                this.driverClassName = "org.h2.Driver"
                this.username = "sa"
                this.password = ""
                maximumPoolSize = 4
                minimumIdle = 1
                connectionTimeout = 5_000L
                isAutoCommit = false
            }
            Database.connect(HikariDataSource(h2Pool))
        }
        TransactionManager.defaultDatabase = db

        transaction(db) {
            SchemaUtils.create(
                ShopsTable,
                StaffTable,
                ShopMembershipsTable,
                CategoriesTable,
                ProductsTable,
                InventoryBatchesTable,
                ConsumablesTable,
                CustomersTable,
                OrdersTable,
                OrderItemsTable,
                RecurringPlansTable,
                LedgerEntriesTable,
                ExpensesTable,
                OnboardingStepsTable,
                OtpChallengesTable,
                RefreshTokensTable,
                RevokedSessionsTable,
                PaymentTransactionsTable,
                PaymentIdempotencyKeysTable,
                ProcessedWebhookEventsTable
            )
        }
        return if (isPostgres) "postgresql" else "h2-postgres-mode"
    }
}
