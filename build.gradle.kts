// Root build: aggregate verification tasks. Module configuration lives in build-logic convention plugins.
plugins {
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.kmp.library) apply false
    alias(libs.plugins.compose.compiler) apply false
    alias(libs.plugins.compose.multiplatform) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.roborazzi) apply false
    alias(libs.plugins.sqldelight) apply false
    alias(libs.plugins.spotless)
}

// Spotless turns a string target into a file tree of the whole project directory, so "*.gradle.kts" here would walk
// every module's build/ while parallel compiles rewrite it ("Could not read path …/dirty-sources.txt"). Name the root
// scripts as files and walk only build-logic.
val buildLogicSources = fileTree("build-logic") { exclude("**/build/**", "**/.gradle/**") }

spotless {
    kotlinGradle {
        target(
            files("build.gradle.kts", "settings.gradle.kts"),
            buildLogicSources.matching { include("**/*.gradle.kts") },
        )
        ktlint(libs.versions.ktlint.get())
    }
    kotlin {
        target(buildLogicSources.matching { include("**/src/**/*.kt") })
        ktlint(libs.versions.ktlint.get())
    }
}

val docsCheck =
    tasks.register<Exec>("docsCheck") {
        group = "verification"
        description = "Checks that paths, links and modules referenced in Markdown docs exist (scripts/check_docs.py)."
        workingDir(rootDir)
        commandLine("python3", "scripts/check_docs.py")
        // Not cached: the result depends on git state (which files exist), which Gradle can't fingerprint.
        outputs.upToDateWhen { false }
    }

val hooksTest =
    tasks.register<Exec>("hooksTest") {
        group = "verification"
        description = "Tests the git hooks, Claude Code hooks and settings, and docsCheck (scripts/test_hooks.py)."
        workingDir(rootDir)
        commandLine("python3", "-I", "scripts/test_hooks.py")
        // Up to date until a tested file or the tests change (the marker file is the output).
        inputs.files("scripts", ".githooks", ".claude/hooks", ".claude/settings.json")
        val marker = layout.buildDirectory.file("hooksTest/passed")
        outputs.file(marker)
        doLast { marker.get().asFile.writeText("ok") }
    }

val gitlinkCheck =
    tasks.register<Exec>("gitlinkCheck") {
        group = "verification"
        description = "Fails if a nested git repository (gitlink) is staged (scripts/check_no_gitlinks.sh)."
        workingDir(rootDir)
        commandLine("sh", "scripts/check_no_gitlinks.sh")
        // Not cached: the result depends on the git index.
        outputs.upToDateWhen { false }
    }

tasks.register<Exec>("installGitHooks") {
    group = "build setup"
    description = "Points git at the repo's hooks in .githooks/ (pre-commit, commit-msg, pre-push). Run once per clone."
    workingDir(rootDir)
    commandLine("git", "config", "core.hooksPath", ".githooks")
}

tasks.register("fastCheck") {
    group = "verification"
    description = "Checks root/build-logic formatting, docs and hooks; subprojects contribute their own fastCheck."
    // Gradle also runs `fastCheck` in every subproject that has one (task-name selection).
    dependsOn("spotlessCheck", docsCheck, gitlinkCheck, hooksTest)
    // The convention plugins' own unit tests (the release version code).
    dependsOn(gradle.includedBuild("build-logic").task(":convention:test"))
}

// Every module: a project with no child projects (`:core` and `:ui` are only folders that group modules).
// A module without a build file would silently drop out of ciBuild, so it fails the build instead.
val modulePaths =
    subprojects.filter { it.childProjects.isEmpty() }.map {
        check(it.buildFile.exists()) { "Module ${it.path} has no build.gradle.kts, so ciBuild would skip it." }
        it.path
    }

// What CI's build job runs; the pre-push hook runs the same task so the two can't drift.
// Task names inside dependsOn() resolve in the root project only (name selection across modules happens
// only on the command line), so each module's tasks are listed by path. Every module applies
// pianoanchor.quality, which provides `fastCheck`; a module without it fails ciBuild ("task not found").
tasks.register("ciBuild") {
    group = "verification"
    description = "Everything CI builds and verifies: fastCheck and check in every module, and the Android app."
    dependsOn("fastCheck", "check", ":app-android:assembleDebug")
    dependsOn(modulePaths.flatMap { listOf("$it:fastCheck", "$it:check") })
}

// Resolves every resolvable configuration of the project (Android test classpaths included, which `fastCheck`
// never resolves) so all artifacts land in the Gradle cache for offline builds. Each project resolves its own
// configurations (Gradle refuses resolution from another project without its lock); `./gradlew warmDependencies`
// runs it in every project. A configuration that fails to resolve is reported as a warning and skipped; the task
// still succeeds, so a configuration with no usable variant cannot block the warm-up.
allprojects {
    tasks.register("warmDependencies") {
        group = "build setup"
        description = "Downloads every resolvable dependency into the Gradle cache, skipping failures."
        notCompatibleWithConfigurationCache("Walks the project's configurations at execution time.")
        doLast {
            var resolved = 0
            val failed = mutableListOf<String>()
            project.configurations.filter { it.isCanBeResolved }.forEach { configuration ->
                try {
                    // The dependency graph resolves strictly (an unresolvable dependency is a failure); the artifact
                    // view is lenient because Android classpaths hold variants the plain view cannot pick between.
                    val unresolved =
                        configuration.incoming.resolutionResult.allDependencies
                            .filterIsInstance<UnresolvedDependencyResult>()
                    check(
                        unresolved.isEmpty(),
                    ) { "unresolved: ${unresolved.joinToString { it.requested.displayName }}" }
                    configuration.incoming
                        .artifactView { isLenient = true }
                        .files.files
                    resolved++
                } catch (e: Exception) {
                    failed += configuration.name
                    logger.info("warmDependencies: ${project.path}:${configuration.name} failed: ${e.message}")
                }
            }
            logger.lifecycle(
                "warmDependencies ${project.path}: resolved $resolved configurations, ${failed.size} failed",
            )
            if (failed.isNotEmpty()) {
                logger.warn(
                    "warmDependencies ${project.path}: not resolved: ${failed.joinToString()}",
                )
            }
        }
    }
}
