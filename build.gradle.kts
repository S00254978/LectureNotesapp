// Load the plugins here but do not apply them yet
// "apply false" means the app module will switch them on
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.ksp) apply false
}
