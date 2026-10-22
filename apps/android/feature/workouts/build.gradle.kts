plugins {
    id("training.android.compose")
}

dependencies {
    implementation(project(":core:domain"))
    implementation(project(":core:designsystem"))
    implementation(project(":core:database"))
    implementation(project(":feature:gps"))
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.coroutines.android)
    implementation(libs.activity.compose)
    testImplementation(libs.junit4)
}

val bundledLibraryAssets =
    tasks.register<Sync>("bundleWorkoutLibrary") {
        from(rootProject.file("../../assets")) { include("opentraining_workout_library.json") }
        into(layout.buildDirectory.dir("generated/libraryAssets"))
    }

android.sourceSets["main"].assets.srcDir(bundledLibraryAssets)
tasks.named("preBuild").configure { dependsOn(bundledLibraryAssets) }
