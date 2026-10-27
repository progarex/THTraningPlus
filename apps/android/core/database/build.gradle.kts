plugins {
    id("training.android.library")
    alias(libs.plugins.ksp)
    alias(libs.plugins.kotlin.serialization)
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

android {
    sourceSets["androidTest"].assets.srcDir("schemas")
}

dependencies {
    implementation(project(":core:domain"))
    api(libs.room.runtime)
    implementation(libs.work.runtime)
    ksp(libs.room.compiler)
    androidTestImplementation(libs.room.testing)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.test.runner)
}
