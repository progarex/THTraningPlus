plugins {
    id("training.kotlin.library")
    alias(libs.plugins.kotlin.serialization)
}

dependencies {
    api(libs.serialization.json)
}
