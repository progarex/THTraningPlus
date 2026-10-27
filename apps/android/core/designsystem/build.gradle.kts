plugins {
    id("training.android.compose")
}

android {
    sourceSets["main"].apply {
        res.srcDir(rootProject.file("../../assets/android/res"))
        assets.srcDir(rootProject.file("../../assets/licenses"))
    }
}

dependencies {
    implementation(libs.core.splashscreen)
    testImplementation(libs.junit4)
}
