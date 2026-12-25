// Top-level Gradle build for RecallKit.
// Plugins are declared here (without applying them) so that all modules share
// the same plugin versions from gradle/libs.versions.toml.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.ksp) apply false
}
