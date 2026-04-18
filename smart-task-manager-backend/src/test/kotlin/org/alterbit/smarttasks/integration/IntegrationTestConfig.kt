package org.alterbit.smarttasks.integration

import io.kotest.core.config.AbstractProjectConfig
import io.kotest.core.extensions.Extension
import io.kotest.core.listeners.BeforeSpecListener
import io.kotest.core.spec.Spec
import org.testcontainers.postgresql.PostgreSQLContainer

object PostgresTestContainer {
    val container: PostgreSQLContainer by lazy {
        PostgreSQLContainer("postgres:16")
            .withDatabaseName("smart_tasks_test")
            .withUsername("test_user")
            .withPassword("test_pass")
            .also { it.start() }
    }
}

object PostgresTestListener : BeforeSpecListener {
    override suspend fun beforeSpec(spec: Spec) {
        PostgresTestContainer.container // ensure container is started
    }
}

class IntegrationProjectConfig : AbstractProjectConfig() {
    override val extensions: List<Extension> = listOf(PostgresTestListener)
}
