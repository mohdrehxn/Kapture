plugins {
    alias(libs.plugins.android) apply false
    // AGP provides built-in Kotlin. Pin its compiler to the Compose plugin version.
    alias(libs.plugins.kotlin) apply false
    alias(libs.plugins.compose) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.hilt) apply false
}
