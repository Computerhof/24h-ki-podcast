import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Reine Kotlin-Logik ohne Android-Abhängigkeit: Datenformate, Suche, Fortschritt, Regeln.
// Lässt sich ohne Android SDK bauen und testen (`./gradlew :core:test`).
plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_17
    }
}

dependencies {
    implementation(libs.kotlinx.serialization.json)
    testImplementation(libs.junit)
}
