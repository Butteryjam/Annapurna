pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "Annapurna"
include(":app")

// Dependabot security pins (alerts #1-#13).
// AGP 9.5.3 is the latest stable release and ML Kit Translate 17.0.3 has no
// patched successor, so their vulnerable transitive dependencies are pinned
// to the first patched (or a compatible later) version instead of upgrading
// a parent. The same pins are forced on the buildscript classpath (AGP and
// Kotlin plugin) and on project configurations, because AGP also resolves
// lint-gradle and its transitive dependencies through project configurations
// (for example the lint classpath), and ML Kit Translate brings OkHttp/Okio
// into the app runtime.
gradle.beforeProject {
    val patchedDependencies = listOf(
        "org.bouncycastle:bcprov-jdk18on:1.87",
        "org.bouncycastle:bcpkix-jdk18on:1.87",
        "org.jdom:jdom2:2.0.6.1",
        "com.google.guava:guava:33.8.0-jre",
        "org.bitbucket.b_c:jose4j:0.9.7",
        "org.apache.commons:commons-lang3:3.22.0",
        "org.jetbrains.kotlin:kotlin-gradle-plugin:2.4.21",
        "org.apache.httpcomponents:httpclient:4.5.14",
        "com.squareup.okhttp3:okhttp:5.5.1",
        "com.squareup.okio:okio:3.19.0"
    )
    buildscript.configurations.configureEach {
        resolutionStrategy {
            patchedDependencies.forEach { force(it) }
        }
    }
    configurations.configureEach {
        resolutionStrategy {
            patchedDependencies.forEach { force(it) }
        }
    }
}
