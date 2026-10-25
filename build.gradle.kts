import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// A plain Kotlin/JVM library rather than an Android one: nothing in it needs
// an Android API — HttpURLConnection and coroutines are all it uses — so it
// builds and tests without the Android SDK, and an Android app consumes the
// jar like any other. Bytecode targets Java 8 for the widest reach.
plugins {
    kotlin("jvm") version "2.1.0"
    `maven-publish`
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
    withSourcesJar()
}

tasks.test {
    useJUnitPlatform()
}

// Publishing waits for the package's own repository and Maven Central
// credentials; the coordinates are settled here so nothing changes then.
publishing {
    publications {
        create<MavenPublication>("maven") {
            artifactId = "push"
            from(components["java"])
            pom {
                name.set("Diver Push")
                description.set("Register push tokens and report notification opens with Diver Push.")
                licenses {
                    license {
                        name.set("MIT")
                    }
                }
            }
        }
    }
}
