plugins {
    id("training.kotlin.library")
    alias(libs.plugins.kotlin.serialization)
    jacoco
}

dependencies {
    api(project(":core:model"))
    testImplementation(libs.junit5)
    testRuntimeOnly(libs.junit.launcher)
}

tasks.test {
    systemProperty("library.seed", rootProject.file("../../assets/opentraining_workout_library.json").absolutePath)
    systemProperty("programs.dir", rootProject.file("app/src/main/assets/programs").absolutePath)
    systemProperty("assets.dir", rootProject.file("app/src/main/assets").absolutePath)
}

jacoco { toolVersion = "0.8.13" }

val sprintClasses =
    listOf(
        "**/ScoreFormatter*.class",
        "**/WeeklyStatsUseCase*.class",
        "**/SessionFacts*.class",
        "**/WorkoutSearch*.class",
    )

tasks.jacocoTestReport {
    dependsOn(tasks.test)
    reports {
        xml.required = true
        html.required = true
    }
    classDirectories.setFrom(files(classDirectories.files.map { fileTree(it) { include(sprintClasses) } }))
}

tasks.jacocoTestCoverageVerification {
    dependsOn(tasks.jacocoTestReport)
    classDirectories.setFrom(tasks.jacocoTestReport.get().classDirectories)
    violationRules {
        rule {
            limit {
                counter = "LINE"
                minimum = "0.90".toBigDecimal()
            }
        }
    }
}
