plugins {
    id("training.android.compose")
}

// Lets JVM tests create a plain Activity to pass through the fake billing (it is never used).
android.testOptions.unitTests.isReturnDefaultValues = true

// Tip Jar: voluntary, consumable Google Play one-time products. Nothing in the app is unlocked by a tip.
dependencies {
    implementation(project(":core:designsystem"))
    implementation(libs.play.billing)
    implementation(libs.coroutines.android)
    implementation(libs.activity.compose)
    implementation(libs.compose.icons)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    testImplementation(libs.junit4)
    testImplementation(libs.coroutines.test)
}
