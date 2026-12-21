import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// A plain Kotlin/JVM library rather than an Android one: nothing in it needs
// an Android API — HttpURLConnection and coroutines are all it uses — so it
// builds and tests without the Android SDK, and an Android app consumes the
// jar like any other. Bytecode targets Java 8 for the widest reach.
plugins {
    kotlin("jvm") version "2.1.0"
    id("com.vanniktech.maven.publish") version "0.34.0"
}

group = "com.usediver"
version = "0.1.0"

repositories {
    mavenCentral()
}

dependencies {
    api("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.10.1")
    testImplementation(kotlin("test"))
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.1")
}

kotlin {
    explicitApi()
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_1_8)
    }
}

java {
    sourceCompatibility = JavaVersion.VERSION_1_8
    targetCompatibility = JavaVersion.VERSION_1_8
}

tasks.test {
    useJUnitPlatform()
}

// Publishes to Maven Central through the Central Portal. The release workflow
// passes the portal token and the signing key as Gradle properties; without a
// key (a local publishToMavenLocal) the artifacts go unsigned.
mavenPublishing {
    publishToMavenCentral(automaticRelease = true)
    if (providers.gradleProperty("signingInMemoryKey").isPresent) signAllPublications()

    coordinates("com.usediver", "push", version.toString())

    pom {
        name.set("Diver Push")
        description.set("Register push tokens and report notification opens with Diver Push.")
        inceptionYear.set("2026")
        url.set("https://github.com/usediver/diver-push-android")
        licenses {
            license {
                name.set("MIT")
                url.set("https://opensource.org/licenses/MIT")
                distribution.set("repo")
            }
        }
        developers {
            developer {
                id.set("mikkelet")
                name.set("Mikkel Thygesen")
                url.set("https://github.com/Mikkelet")
            }
        }
        scm {
            url.set("https://github.com/usediver/diver-push-android")
            connection.set("scm:git:git://github.com/usediver/diver-push-android.git")
            developerConnection.set("scm:git:ssh://git@github.com/usediver/diver-push-android.git")
        }
    }
}
