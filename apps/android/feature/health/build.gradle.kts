plugins {
    id("training.android.compose")
}

dependencies {
    implementation(project(":core:database"))
    implementation(project(":core:domain"))
    implementation(libs.health.connect)
    implementation(libs.activity.compose)
    implementation(libs.core.ktx)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.coroutines.android)
    testImplementation(libs.junit4)
}
