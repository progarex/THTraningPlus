import java.net.URI
import java.util.Properties
import javax.inject.Inject

plugins {
    id("training.android.compose")
}

abstract class BundleWorkoutLibrary : DefaultTask() {
    @get:InputFile
    abstract val libraryFile: RegularFileProperty

    @get:OutputDirectory
    abstract val assetsDirectory: DirectoryProperty

    @get:Inject
    abstract val fileSystemOperations: FileSystemOperations

    @TaskAction
    fun bundle() {
        fileSystemOperations.sync {
            from(libraryFile)
            into(assetsDirectory)
        }
    }
}

android.buildFeatures.buildConfig = true

dependencies {
    implementation(libs.work.runtime)
    implementation(project(":feature:health"))
    implementation(project(":core:domain"))
    implementation(project(":core:designsystem"))
    implementation(project(":core:database"))
    implementation(project(":core:featureflags"))
    implementation(project(":feature:gps"))
    implementation(project(":feature:share"))
    implementation(project(":feature:competition"))
    implementation(project(":feature:support"))
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.coroutines.android)
    implementation(libs.activity.compose)
    implementation(libs.camera.core)
    implementation(libs.camera.camera2)
    implementation(libs.camera.lifecycle)
    implementation(libs.camera.view)
    implementation(libs.tesseract)
    implementation("com.google.guava:guava:33.3.1-android")
    testImplementation(libs.junit4)
}

val bundledLibraryAssets =
    tasks.register<BundleWorkoutLibrary>("bundleWorkoutLibrary") {
        libraryFile.set(rootProject.file("../../assets/opentraining_workout_library.json"))
        assetsDirectory.set(layout.buildDirectory.dir("generated/libraryAssets"))
    }

androidComponents.onVariants { variant ->
    variant.sources.assets?.addGeneratedSourceDirectory(bundledLibraryAssets) { it.assetsDirectory }
}

val onlineProperties =
    Properties().apply {
        rootProject.file("local.properties").takeIf { it.isFile }?.inputStream()?.use { load(it) }
    }

fun onlineSetting(name: String): String =
    (providers.gradleProperty(name).orNull ?: providers.environmentVariable(name).orNull ?: onlineProperties.getProperty(name, ""))
        .replace("\\", "\\\\").replace("\"", "\\\"")

val requireOnlineRelease = providers.gradleProperty("REQUIRE_ONLINE_RELEASE").orNull == "true"
val validateOnlineRelease =
    tasks.register("validateOnlineRelease") {
        doLast {
            if (requireOnlineRelease) {
                val endpoint = URI(onlineSetting("APP_API_BASE_URL"))
                check(
                    endpoint.scheme == "https" && !endpoint.host.isNullOrBlank() &&
                        endpoint.userInfo == null && endpoint.query == null &&
                        endpoint.fragment == null && endpoint.path == "/api/app/v1",
                ) { "Online release requires the deployed HTTPS /api/app/v1 endpoint." }
                check(Regex("^[A-Za-z0-9_-]{43}$").matches(onlineSetting("APP_API_KEY"))) {
                    "Online release requires an Android-generated 32-byte build key."
                }
            }
        }
    }
tasks.named("preBuild").configure { dependsOn(validateOnlineRelease) }

android.defaultConfig {
    buildConfigField("String", "APP_API_BASE_URL", "\"${onlineSetting("APP_API_BASE_URL")}\"")
    buildConfigField("String", "APP_API_KEY", "\"${onlineSetting("APP_API_KEY")}\"")
}
