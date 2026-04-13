package org.alterbit.smarttasks.integration

import io.kotest.core.config.AbstractProjectConfig
import io.kotest.core.extensions.Extension
import io.kotest.core.listeners.BeforeSpecListener
import io.kotest.core.spec.Spec
import org.testcontainers.DockerClientFactory
import org.testcontainers.containers.PostgreSQLContainer

object PostgresTestContainer {
    val container: PostgreSQLContainer<*> by lazy {
        configureDockerSocket()
        PostgreSQLContainer("postgres:16")
            .withDatabaseName("smart_tasks_test")
            .withUsername("test_user")
            .withPassword("test_pass")
            .also { it.start() }
    }

    /**
     * Resolve the Docker socket that actually responds to the full Docker API.
     * Docker Desktop on macOS exposes several sockets; only the raw daemon socket
     * handles versioned API requests (>= v1.40 required by Docker 29+).
     * We find the first socket that exists and configure Testcontainers to use it.
     */
    private fun configureDockerSocket() {
        // If the user already set DOCKER_HOST explicitly, respect it
        if (System.getenv("DOCKER_HOST") != null) return

        val home = System.getProperty("user.home")
        val candidates = listOf(
            "$home/Library/Containers/com.docker.docker/Data/docker.raw.sock",
            "$home/.docker/run/docker.sock",
            "$home/.colima/docker.sock",
            "/var/run/docker.sock",
        )
        val socket = candidates.firstOrNull { java.io.File(it).exists() }
            ?: return

        // Set the property that EnvironmentAndSystemPropertyClientProviderStrategy reads
        System.setProperty("DOCKER_HOST", "unix://$socket")
        // Also set as env-equivalent system properties that docker-java checks
        System.setProperty("docker.host", "unix://$socket")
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
