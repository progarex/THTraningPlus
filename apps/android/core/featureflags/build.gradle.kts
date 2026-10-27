plugins {
    id("training.android.library")
}

android.buildFeatures.buildConfig = true

// Build-time only: flip with -Ptrainingplus.online=true (clubs + online account) or -Ptrainingplus.appFunctions=true.
fun flag(name: String): String = (providers.gradleProperty(name).orNull == "true").toString()

android.defaultConfig {
    buildConfigField("boolean", "ONLINE_ENABLED", flag("trainingplus.online"))
    buildConfigField("boolean", "APP_FUNCTIONS_ENABLED", flag("trainingplus.appFunctions"))
}

dependencies {
    testImplementation(libs.junit4)
}

tasks.withType<Test>().configureEach {
    systemProperty("trainingplus.online", flag("trainingplus.online"))
    systemProperty("trainingplus.appFunctions", flag("trainingplus.appFunctions"))
}
