package org.alterbit.smarttasks.service

import org.jetbrains.exposed.sql.transactions.experimental.newSuspendedTransaction
import org.slf4j.LoggerFactory

/**
 * Provides database readiness information for the health/ready endpoint.
 * Encapsulates the Exposed dependency so that [org.alterbit.smarttasks.routes.HealthRoutes]
 * has no direct framework imports.
 */
class HealthService {

    private val log = LoggerFactory.getLogger(HealthService::class.java)

    /**
     * Returns `true` if the database can be reached, `false` otherwise.
     * Any exception is logged server-side so the caller only receives a boolean.
     */
    suspend fun isDatabaseReady(): Boolean = try {
        newSuspendedTransaction {
            exec("SELECT 1") {}
        }
        true
    } catch (e: Exception) {
        log.error("Database health check failed", e)
        false
    }
}
