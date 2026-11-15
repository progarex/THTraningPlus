plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
    alias(libs.plugins.detekt)
}

android {
    namespace = "dev.trainingplus"
    compileSdk = 36

    defaultConfig {
        applicationId = "dev.trainingplus.journal"
        minSdk = 26
        targetSdk = 36
        versionCode = 5
        versionName = "1.3.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    buildFeatures { compose = true }
    bundle {
        language {
            enableSplit = false
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    lint {
        abortOnError = true
        checkDependencies = true
    }
    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }
    val releaseKeystore = providers.environmentVariable("ANDROID_KEYSTORE_FILE").orNull
    signingConfigs {
        if (releaseKeystore != null) {
            create("release") {
                storeFile = file(releaseKeystore)
                storePassword = providers.environmentVariable("ANDROID_STORE_PASSWORD").get()
                keyAlias = providers.environmentVariable("ANDROID_KEY_ALIAS").get()
                keyPassword = providers.environmentVariable("ANDROID_KEY_PASSWORD").get()
            }
        }
    }
    buildTypes {
        create("preview") {
            initWith(getByName("debug"))
            applicationIdSuffix = ".preview"
            versionNameSuffix = "-goals-preview"
            matchingFallbacks += listOf("debug")
            resValue("string", "app_name", "OpenTraining+ Test")
        }
        release {
            if (releaseKeystore != null) signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
}

detekt {
    buildUponDefaultConfig = true
}

dependencies {
    implementation(project(":core:database"))
    implementation(project(":core:designsystem"))
    implementation(project(":feature:profile"))
    implementation(project(":feature:workouts"))
    implementation(project(":feature:session"))
    implementation(project(":feature:history"))
    implementation(project(":feature:records"))
    implementation(project(":feature:gps"))
    implementation(project(":feature:share"))
    implementation(project(":feature:community"))
    implementation(project(":feature:support"))
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    val composeBom = platform(libs.compose.bom)
    implementation(composeBom)
    androidTestImplementation(composeBom)
    implementation(libs.activity.compose)
    implementation(libs.compose.ui)
    implementation(libs.compose.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.icons)
    implementation(libs.core.splashscreen)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.coroutines.android)
    debugImplementation(libs.compose.tooling)
    debugImplementation(libs.compose.test.manifest)
    testImplementation(libs.junit4)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.test.runner)
    androidTestImplementation(libs.espresso)
    androidTestImplementation(libs.compose.test)
    androidTestImplementation(libs.play.location)
    androidTestImplementation(libs.uiautomator)
    androidTestImplementation(project(":core:domain"))
    androidTestImplementation(project(":core:featureflags"))
    androidTestImplementation(project(":feature:competition"))
    androidTestImplementation(project(":feature:health"))
}
