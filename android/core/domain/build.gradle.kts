plugins {
    id("org.jetbrains.kotlin.jvm")
}

// Pure Kotlin: models and business rules only. No Android or Firebase imports.
kotlin { jvmToolchain(17) }

dependencies {
    testImplementation(libs.junit)
}
