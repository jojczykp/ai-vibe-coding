import java.io.File
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    kotlin("jvm") version "2.3.0"
    kotlin("plugin.serialization") version "2.3.0"
    id("io.ktor.plugin") version "3.4.0"
    jacoco
}

group = "org.alterbit"
version = "1.0.0"

application {
    mainClass.set("org.alterbit.smarttasks.ApplicationKt")
    applicationDefaultJvmArgs = listOf("-Dio.ktor.development=${properties["io.ktor.development"] ?: "false"}")
}

tasks.named<JavaExec>("run") {
    val envFile = file(".env")
    if (envFile.exists()) {
        envFile.readLines()
            .filter { it.isNotBlank() && !it.startsWith("#") && "=" in it }
            .forEach { line ->
                val (key, value) = line.split("=", limit = 2)
                environment(key.trim(), value.trim())
            }
    }
}

kotlin {
    jvmToolchain(25)
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_25)
    }
}

repositories {
    mavenCentral()
}

val ktorVersion = "3.4.0"
val exposedVersion = "0.61.0"
val kotestVersion = "6.1.0"
val testcontainersVersion = "2.0.4"
val koinVersion = "4.0.0"

dependencies {
    // Ktor server
    implementation("io.ktor:ktor-server-core-jvm:$ktorVersion")
    implementation("io.ktor:ktor-server-netty-jvm:$ktorVersion")
    implementation("io.ktor:ktor-server-content-negotiation-jvm:$ktorVersion")
    implementation("io.ktor:ktor-server-auth-jvm:$ktorVersion")
    implementation("io.ktor:ktor-server-auth-jwt-jvm:$ktorVersion")
    implementation("io.ktor:ktor-server-status-pages-jvm:$ktorVersion")
    implementation("io.ktor:ktor-server-call-logging-jvm:$ktorVersion")
    implementation("io.ktor:ktor-server-request-validation:$ktorVersion")
    implementation("io.ktor:ktor-server-openapi:$ktorVersion")
    implementation("io.ktor:ktor-server-swagger:$ktorVersion")

    // Ktor client (for AI API calls)
    implementation("io.ktor:ktor-client-core-jvm:$ktorVersion")
    implementation("io.ktor:ktor-client-cio-jvm:$ktorVersion")
    implementation("io.ktor:ktor-client-content-negotiation-jvm:$ktorVersion")

    // Serialization
    implementation("io.ktor:ktor-serialization-kotlinx-json-jvm:$ktorVersion")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.8.0")

    // Exposed ORM
    implementation("org.jetbrains.exposed:exposed-core:$exposedVersion")
    implementation("org.jetbrains.exposed:exposed-dao:$exposedVersion")
    implementation("org.jetbrains.exposed:exposed-jdbc:$exposedVersion")
    implementation("org.jetbrains.exposed:exposed-java-time:$exposedVersion")
    implementation("org.jetbrains.exposed:exposed-json:$exposedVersion")

    // Database
    implementation("org.postgresql:postgresql:42.7.4")
    implementation("com.zaxxer:HikariCP:6.2.1")

    // Flyway
    implementation("org.flywaydb:flyway-core:10.21.0")
    implementation("org.flywaydb:flyway-database-postgresql:10.21.0")

    // Koin DI
    implementation("io.insert-koin:koin-ktor:$koinVersion")
    implementation("io.insert-koin:koin-logger-slf4j:$koinVersion")

    // Password hashing
    implementation("org.mindrot:jbcrypt:0.4")

    // Logging
    implementation("ch.qos.logback:logback-classic:1.5.18")

    // Coroutines
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.10.1")

    // Testing — Kotest
    testImplementation("io.kotest:kotest-runner-junit5:$kotestVersion")
    testImplementation("io.kotest:kotest-assertions-core:$kotestVersion")
    testImplementation("io.kotest:kotest-property:$kotestVersion")

    // Testing — Ktor test host
    testImplementation("io.ktor:ktor-server-test-host-jvm:$ktorVersion")

    // Testing — Testcontainers
    testImplementation("org.testcontainers:testcontainers:1.21.3")
    testImplementation("org.testcontainers:postgresql:1.21.3")
    testImplementation("org.testcontainers:junit-jupiter:1.21.3")
    // docker-java-core needed for custom DockerClientProviderStrategy
    testImplementation("com.github.docker-java:docker-java-core:3.4.2")
    testImplementation("com.github.docker-java:docker-java-transport-zerodep:3.4.2")

    // Testing — Mockk
    testImplementation("io.mockk:mockk:1.13.14")

    // Testing — Ktor mock HTTP engine for OpenAiProviderClient tests
    testImplementation("io.ktor:ktor-client-mock:$ktorVersion")

    // Testing — Koin test
    testImplementation("io.insert-koin:koin-test:$koinVersion")

    // Testing — REST Assured (e2e tests against live server)
    testImplementation("io.rest-assured:rest-assured:5.5.0")
    testImplementation("io.rest-assured:kotlin-extensions:5.5.0")
}

// Three explicit source sets so IntelliJ shows three distinct blue test roots:
//   test            → src/test/kotlin/.../unit         (./gradlew test)
//   integrationTest → src/test/kotlin/.../integration  (./gradlew integrationTest)
//   e2eTest         → src/test/kotlin/.../e2e          (./gradlew e2eTest)
sourceSets {
    // Narrow the default test source set to the unit/ sub-folder so that IntelliJ
    // marks it as a blue test root — exactly as it does for integrationTest below.
    named("test") {
        kotlin.setSrcDirs(listOf("src/test/kotlin/org/alterbit/smarttasks/unit"))
        resources.setSrcDirs(listOf("src/test/resources"))
    }
    create("integrationTest") {
        kotlin.srcDir("src/test/kotlin/org/alterbit/smarttasks/integration")
        kotlin.srcDir("src/test/kotlin/org/alterbit/smarttasks/testcommon")
        resources.srcDir("src/test/resources")
        compileClasspath += sourceSets["main"].output + configurations["testRuntimeClasspath"]
        runtimeClasspath += output + compileClasspath
    }
    create("e2eTest") {
        kotlin.srcDir("src/test/kotlin/org/alterbit/smarttasks/e2e")
        kotlin.srcDir("src/test/kotlin/org/alterbit/smarttasks/testcommon")
        resources.srcDir("src/test/resources")
        compileClasspath += sourceSets["main"].output + configurations["testRuntimeClasspath"]
        runtimeClasspath += output + compileClasspath
    }
}

val dockerSocket = System.getenv("DOCKER_SOCKET")
    ?: listOf(
        "${System.getProperty("user.home")}/Library/Containers/com.docker.docker/Data/docker.raw.sock",
        "${System.getProperty("user.home")}/.docker/run/docker.sock",
        "${System.getProperty("user.home")}/.colima/docker.sock",
        "/var/run/docker.sock",
    ).firstOrNull { File(it).exists() } ?: "/var/run/docker.sock"

val dockerHost = System.getenv("DOCKER_HOST") ?: "unix://$dockerSocket"

val integrationTest by tasks.registering(Test::class) {
    description = "Runs integration tests."
    group = "verification"
    testClassesDirs = sourceSets["integrationTest"].output.classesDirs
    classpath = sourceSets["integrationTest"].runtimeClasspath
    useJUnitPlatform()
    shouldRunAfter(tasks.test)
    environment("DOCKER_HOST", dockerHost)
    environment("TESTCONTAINERS_RYUK_DISABLED", "true")
    environment("DOCKER_API_VERSION", "1.41")
    jvmArgs(
        "-Dtestcontainers.reuse.enable=false",
        "-DDOCKER_HOST=$dockerHost",
        "-DDOCKER_API_VERSION=1.41",
    )
    extensions.configure(JacocoTaskExtension::class) {
        isEnabled = true
        destinationFile = layout.buildDirectory.file("jacoco/integrationTest.exec").get().asFile
    }
}

val e2eTest = task<Test>("e2eTest") {
    description = "Runs end-to-end tests."
    group = "verification"
    testClassesDirs = sourceSets["e2eTest"].output.classesDirs
    classpath = sourceSets["e2eTest"].runtimeClasspath
    useJUnitPlatform()
    shouldRunAfter("integrationTest")
    environment("DOCKER_HOST", dockerHost)
    environment("TESTCONTAINERS_RYUK_DISABLED", "true")
    environment("DOCKER_API_VERSION", "1.41")
    jvmArgs(
        "-Dtestcontainers.reuse.enable=false",
        "-DDOCKER_HOST=$dockerHost",
        "-DDOCKER_API_VERSION=1.41",
    )
    extensions.configure(JacocoTaskExtension::class) {
        isEnabled = true
        destinationFile = layout.buildDirectory.file("jacoco/e2eTest.exec").get().asFile
    }
}

tasks.test {
    useJUnitPlatform()
    exclude("**/integration/**")
    exclude("**/e2e/**")
    environment("DOCKER_HOST", dockerHost)
    // MockK uses ByteBuddy to mock final Kotlin classes.
    // byte-buddy-agent enables class retransformation (required for inline mocking).
    // net.bytebuddy.experimental=true allows ByteBuddy to work with JVM versions newer
    // than its declared maximum (here JVM 25 vs. the declared max of JVM 23).
    doFirst {
        val agentJar = classpath.find { it.name.contains("byte-buddy-agent") }
        if (agentJar != null) jvmArgs("-javaagent:${agentJar.absolutePath}")
    }
    jvmArgs("-Dnet.bytebuddy.experimental=true")
}

tasks.check {
    dependsOn(integrationTest, e2eTest)
}

tasks.jacocoTestReport {
    dependsOn(tasks.test, integrationTest, e2eTest)
    executionData.setFrom(
        fileTree(layout.buildDirectory).include(
            "jacoco/test.exec",
            "jacoco/integrationTest.exec",
            "jacoco/e2eTest.exec",
        )
    )
    // Exclude infrastructure classes that can only be exercised against a live database
    // or at application start-up.  These are fully covered by integration tests when
    // Docker is available in CI; excluding them here keeps the unit-test coverage
    // measurement meaningful and achievable in DB-less environments.
    classDirectories.setFrom(
        fileTree(layout.buildDirectory.dir("classes/kotlin/main")).apply {
            exclude(
                "**/data/repository/**",        // Exposed repositories → need real PostgreSQL
                "**/data/table/**",             // Exposed schema objects   → need real PostgreSQL
                "**/config/DatabaseFactory*",   // HikariCP setup           → need real PostgreSQL
                "**/plugins/DependencyInjectionKt*", // Koin wiring with DB → need real PostgreSQL
                "**/ApplicationKt*",            // main() entry point       → deployment test
            )
        }
    )
    reports {
        xml.required.set(true)
        html.required.set(true)
    }
}


