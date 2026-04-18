package org.alterbit.smarttasks.plugins

import io.ktor.client.*
import io.ktor.client.engine.cio.*
import io.ktor.client.plugins.contentnegotiation.*
import io.ktor.serialization.kotlinx.json.*
import io.ktor.server.application.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.serialization.json.Json
import org.alterbit.smarttasks.config.AppConfig
import org.alterbit.smarttasks.config.DatabaseFactory
import org.alterbit.smarttasks.config.loadAppConfig
import org.alterbit.smarttasks.data.ai.OpenAiProviderClient
import org.alterbit.smarttasks.data.repository.*
import org.alterbit.smarttasks.domain.client.AiProviderClient
import org.alterbit.smarttasks.domain.repository.*
import org.alterbit.smarttasks.service.*
import org.koin.dsl.module
import org.koin.ktor.ext.inject
import org.koin.ktor.plugin.Koin
import org.koin.logger.slf4jLogger

fun Application.configureDependencyInjection() {
    val appConfig = loadAppConfig()

    // Application-lifecycle-scoped coroutine scope for background tasks.
    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    monitor.subscribe(ApplicationStopped) { applicationScope.cancel() }

    install(Koin) {
        slf4jLogger()
        modules(
            module {
                single { appConfig }
                single { applicationScope }

                // Repositories
                single<UserRepository> { ExposedUserRepository() }
                single<CategoryRepository> { ExposedCategoryRepository() }
                single<TaskRepository> { ExposedTaskRepository() }
                single<AiLogRepository> { ExposedAiLogRepository() }

                // HTTP client for AI provider
                single {
                    HttpClient(CIO) {
                        install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
                        engine { requestTimeout = appConfig.ai.timeoutSeconds * 1000 }
                    }
                }

                // AI provider client (data layer, bound to domain interface)
                single<AiProviderClient> { OpenAiProviderClient(get(), appConfig.ai) }

                // Services
                single { AuthService(appConfig.jwt) }
                single { UserService(get()) }
                single { CategoryService(get()) }
                single { TaskService(get(), get()) }
                single { AiPrioritizationService(get(), get(), get(), appConfig.ai, get()) }
                single { HealthService() }
            }
        )
    }
}

fun Application.configureDatabase() {
    val appConfig by inject<AppConfig>()
    DatabaseFactory.init(appConfig.database)
}

