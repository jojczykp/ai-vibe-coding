package org.alterbit.smarttasks.integration.docker

import com.github.dockerjava.api.DockerClient
import com.github.dockerjava.core.DefaultDockerClientConfig
import com.github.dockerjava.core.DockerClientImpl
import com.github.dockerjava.zerodep.ZerodepDockerHttpClient
import org.testcontainers.dockerclient.DockerClientProviderStrategy
import org.testcontainers.dockerclient.TransportConfig
import java.net.URI
import java.time.Duration

/**
 * Custom Testcontainers strategy that connects to the Docker daemon socket directly.
 *
 * Docker 29+ requires API >= v1.40. The default docker-java negotiation starts at v1.32
 * which Docker 29 rejects. This strategy sets apiVersion=1.41 explicitly and resolves
 * the first real daemon socket (not Docker Desktop's CLI proxy socket).
 */
class RawSocketDockerClientProviderStrategy : DockerClientProviderStrategy() {

    companion object {
        private val SOCKET_CANDIDATES = listOf(
            "${System.getProperty("user.home")}/Library/Containers/com.docker.docker/Data/docker.raw.sock",
            "${System.getProperty("user.home")}/.docker/run/docker.sock",
            "${System.getProperty("user.home")}/.colima/docker.sock",
            "/var/run/docker.sock",
        )
    }

    private val socketPath: String? = SOCKET_CANDIDATES.firstOrNull { java.io.File(it).exists() }

    override fun isApplicable(): Boolean = socketPath != null

    override fun getDescription(): String = "Raw Docker socket strategy (socket=$socketPath)"

    override fun getPriority(): Int = 200  // higher than built-in strategies (~100)

    override fun getTransportConfig(): TransportConfig =
        TransportConfig.builder()
            .dockerHost(URI.create("unix://$socketPath"))
            .build()

    override fun getDockerClient(): DockerClient {
        val uri = URI.create("unix://$socketPath")
        val config = DefaultDockerClientConfig.createDefaultConfigBuilder()
            .withDockerHost(uri.toString())
            .withApiVersion("1.41")
            .build()
        val httpClient = ZerodepDockerHttpClient.Builder()
            .dockerHost(uri)
            .connectionTimeout(Duration.ofSeconds(5))
            .responseTimeout(Duration.ofSeconds(30))
            .build()
        return DockerClientImpl.getInstance(config, httpClient)
    }
}
