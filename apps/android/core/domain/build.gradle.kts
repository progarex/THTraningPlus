plugins {
    id("training.kotlin.library")
}

dependencies {
    api(project(":core:model"))
    testImplementation(libs.junit5)
    testRuntimeOnly(libs.junit.launcher)
}

tasks.test {
    systemProperty("library.seed", rootProject.file("../../assets/opentraining_workout_library.json").absolutePath)
}
