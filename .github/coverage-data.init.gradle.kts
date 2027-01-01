// Coverage Delta runs this for both the pull request head and the base
// checkout. The base checkout predates the coverage data fix in the app
// module, so point every JaCoCo report task at the coverage data files
// under the build outputs instead of one exact file.
import org.gradle.testing.jacoco.tasks.JacocoReport

allprojects {
    tasks.withType<JacocoReport>().configureEach {
        executionData.setFrom(
            fileTree(layout.buildDirectory.dir("outputs")) {
                include("**/*.ec", "**/*.exec")
            }
        )
    }
}
