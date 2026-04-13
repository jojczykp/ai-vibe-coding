package org.alterbit.smarttasks.plugins

import io.ktor.client.*
import io.ktor.client.engine.cio.*
import io.ktor.client.plugins.contentnegotiation.*
import io.ktor.serialization.kotlinx.json.*
import io.ktor.server.application.*
import kotlinx.serialization.json.Json
import org.alterbit.smarttasks.config.AppConfig
import org.alterbit.smarttasks.config.DatabaseFactory
import org.alterbit.smarttasks.config.loadAppConfig
import org.alterbit.smarttasks.data.repository.*
import org.alterbit.smarttasks.domain.repository.*
import org.alterbit.smarttasks.service.*
import org.koin.dsl.module
import org.koin.ktor.plugin.Koin
import org.koin.logger.slf4jLogger

fun Application.configureDependencyInjection() {
    val appConfig = loadAppConfig()

    install(Koin) {
        slf4jLogger()
        modules(
            module {
                single { appConfig }
                single<UserRepository> { ExposedUserRepository() }
                single<CategoryRepository> { ExposedCategoryRepository() }
                single<TaskRepository> { ExposedTaskRepository() }
                single<AiLogRepository> { ExposedAiLogRepository() }
                single {
                    HttpClient(CIO) {
                        install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
                        engine { requestTimeout = appConfig.ai.timeoutSeconds * 1000 }
                    }
                }
                single { UserService(get()) }
                single { CategoryService(get()) }
                single { TaskService(get(), get()) }
                single { AiPrioritizationService(get(), get(), get(), appConfig.ai) }
            }
        )
    }
}

fun Application.configureDatabase() {
    val appConfig = loadAppConfig()
    DatabaseFactory.init(appConfig.database)
}

