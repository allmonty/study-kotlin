plugins {
    alias(libs.plugins.kotlin.jvm)
    // Makes Spring-annotated classes `open`: Kotlin classes are final by default, Spring proxies need subclasses.
    alias(libs.plugins.kotlin.spring)
    alias(libs.plugins.spring.boot)
    alias(libs.plugins.spring.dependency.management)
    alias(libs.plugins.detekt)
    alias(libs.plugins.spotless)
}

group = "dev.study"
version = "0.1.0"

kotlin {
    jvmToolchain(25)
    compilerOptions {
        allWarningsAsErrors = true
        extraWarnings = true
        // No -Xjsr305 flag: Spring 7 uses JSpecify annotations, which Kotlin 2.1+ enforces strictly by default.
    }
}

repositories { mavenCentral() }

dependencyManagement {
    imports {
        mavenBom(
            libs.spring.modulith.bom
                .get()
                .toString(),
        )
    }
}

dependencies {
    implementation(libs.spring.boot.starter.webmvc)
    implementation(libs.spring.boot.starter.actuator)
    implementation(libs.spring.boot.starter.jdbc)
    implementation(libs.spring.boot.starter.flyway)
    implementation(libs.jackson.kotlin)
    implementation(libs.kotlin.reflect)
    // Lets Spring MVC call `suspend fun` controllers.
    implementation(libs.kotlinx.coroutines.reactor)
    runtimeOnly(libs.flyway.postgresql)
    runtimeOnly(libs.postgresql)

    testImplementation(libs.spring.boot.starter.webmvc.test)
    testImplementation(libs.spring.boot.testcontainers)
    testImplementation(libs.spring.modulith.starter.test)
    testImplementation(libs.kotlin.test.junit5)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.testcontainers.junit)
    testImplementation(libs.testcontainers.postgresql)
    testRuntimeOnly(libs.junit.platform.launcher)
}

tasks.test {
    useJUnitPlatform()
    // Show expected/actual and the stack trace in the console, not only in the HTML report.
    testLogging {
        events("failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}

detekt {
    buildUponDefaultConfig = true
    config.setFrom("config/detekt/detekt.yml")
}

spotless {
    kotlin { ktlint(libs.versions.ktlint.get()) }
    kotlinGradle { ktlint(libs.versions.ktlint.get()) }
}

// detekt runs its own Kotlin compiler; pin it to the version detekt was built with (see detekt docs).
configurations.matching { it.name == "detekt" }.configureEach {
    resolutionStrategy.eachDependency {
        if (requested.group == "org.jetbrains.kotlin") {
            useVersion(
                libs.versions.detekt.kotlin
                    .get(),
            )
        }
    }
}

// Coroutine debug mode: thread names show the coroutine (`@fighter-2#5`) and stack traces get coroutine frames.
tasks.bootRun { jvmArgs("-Dkotlinx.coroutines.debug") }

// `./gradlew bootBuildImage` builds an OCI image with Cloud Native Buildpacks: no Dockerfile to maintain.
tasks.bootBuildImage {
    imageName = "battle-arena:latest"
    environment = mapOf("BP_JVM_VERSION" to "25")
}
