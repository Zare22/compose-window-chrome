import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(project(":compose-window-chrome"))
    implementation(compose.desktop.currentOs)
}

compose.desktop {
    application {
        mainClass = "hr.kotwave.windowchrome.sample.MainKt"
    }
}

tasks.withType<JavaExec>().matching { it.name == "run" }.configureEach {
    providers.systemProperty("sample.linuxCustomChrome").orNull?.let {
        systemProperty("sample.linuxCustomChrome", it)
    }
}
