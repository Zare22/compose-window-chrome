import com.vanniktech.maven.publish.JavadocJar
import com.vanniktech.maven.publish.KotlinJvm
import com.vanniktech.maven.publish.SourcesJar
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.abi.ExperimentalAbiValidation

plugins {
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.dokka)
    alias(libs.plugins.vanniktechMavenPublish)
}

group = property("GROUP").toString()
version = property("VERSION_NAME").toString()

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    explicitApi()
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
        freeCompilerArgs.add("-Xjdk-release=17")
    }
    @OptIn(ExperimentalAbiValidation::class)
    abiValidation()
}

dependencies {
    api(libs.compose.runtime)
    api(libs.compose.foundation)
    api(libs.compose.ui)

    implementation(libs.jna)
    implementation(libs.jna.platform)

    testImplementation(kotlin("test"))
    testImplementation(compose.desktop.currentOs)
    testImplementation(libs.compose.ui.test.junit4)
}

tasks.withType<Test>().configureEach {
    useJUnit()
}

mavenPublishing {
    coordinates(
        groupId = group.toString(),
        artifactId = "compose-window-chrome",
        version = version.toString(),
    )

    configure(
        KotlinJvm(
            javadocJar = JavadocJar.Dokka("dokkaGeneratePublicationHtml"),
            sourcesJar = SourcesJar.Sources(),
        ),
    )

    publishToMavenCentral(automaticRelease = false)

    val hasSigningCredentials = listOf(
        providers.gradleProperty("signingInMemoryKey"),
        providers.gradleProperty("signing.secretKeyRingFile"),
        providers.gradleProperty("signing.gnupg.keyName"),
        providers.environmentVariable("ORG_GRADLE_PROJECT_signingInMemoryKey"),
    ).any { it.map(String::isNotBlank).getOrElse(false) }
    if (hasSigningCredentials) {
        signAllPublications()
    }

    pom {
        name.set("Compose Window Chrome")
        description.set(
            "Native custom window chrome for Compose Multiplatform Desktop on Windows, macOS, and Linux — zero JetBrains Runtime (JBR) required.",
        )
        inceptionYear.set("2026")
        url.set("https://github.com/Zare22/compose-window-chrome")

        licenses {
            license {
                name.set("The Apache License, Version 2.0")
                url.set("https://www.apache.org/licenses/LICENSE-2.0.txt")
                distribution.set("repo")
            }
        }

        developers {
            developer {
                id.set("Zare22")
                name.set("Leo (Kotwave)")
                url.set("https://github.com/Zare22")
            }
        }

        scm {
            url.set("https://github.com/Zare22/compose-window-chrome")
            connection.set("scm:git:git://github.com/Zare22/compose-window-chrome.git")
            developerConnection.set("scm:git:ssh://git@github.com/Zare22/compose-window-chrome.git")
        }
    }
}
