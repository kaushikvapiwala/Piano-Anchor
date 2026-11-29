plugins {
    id("pianoanchor.android-app")
}

// Emulator end-to-end test (docs/adr/0021-emulator-end-to-end-tests.md): `./gradlew :app-android:atdPixelDebugAndroidTest`
// runs src/androidTest on a Gradle Managed Device (needs KVM), against the virtual piano in src/debug. Not part of
// fastCheck, check or ciBuild; e2e.yml runs it.
android {
    buildFeatures { buildConfig = true }
    defaultConfig {
        // The GitHub repository the update check asks for its latest release: the one place a fork changes.
        buildConfigField("String", "UPDATE_REPOSITORY", "\"kaushikvapiwala/Piano-Anchor\"")
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // With the orchestrator, every test starts on an empty app: no database, no known pianos.
        testInstrumentationRunnerArguments["clearPackageData"] = "true"
    }
    // Release signing (docs/RELEASING.md): release.yml decodes the keystore to a temp file and sets these four
    // variables. Without them (local builds) the release APK is built unsigned, which still checks the R8 rules.
    val keystoreFile = System.getenv("ANDROID_KEYSTORE_FILE")
    // Debug signing (docs/RELEASING.md, step 5): Google sign-in only works with a key whose SHA-1 is registered, so
    // debug builds use the one fixed debug key when -PpianoanchorDebugKeystore=<path to piano-anchor-debug.jks> is
    // given (ci.yml decodes the ANDROID_DEBUG_KEYSTORE_BASE64 secret and sets it). Without it they use Android's
    // default debug key and BuildConfig.SIGN_IN_KEY_REGISTERED is false: the app then says sign-in isn't available.
    val debugKeystore = providers.gradleProperty("pianoanchorDebugKeystore").orNull
    signingConfigs {
        if (debugKeystore != null) {
            getByName("debug") {
                storeFile = file(debugKeystore)
                storePassword = "android"
                keyAlias = "androiddebugkey"
                keyPassword = "android"
            }
        }
        if (keystoreFile != null) {
            create("release") {
                storeFile = file(keystoreFile)
                storePassword = System.getenv("ANDROID_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("ANDROID_KEY_ALIAS")
                keyPassword = System.getenv("ANDROID_KEY_PASSWORD")
            }
        }
    }
    buildTypes {
        debug {
            buildConfigField("boolean", "SIGN_IN_KEY_REGISTERED", (debugKeystore != null).toString())
        }
        release {
            // Only the release key is registered with Google; an unsigned local release build can't sign in.
            buildConfigField("boolean", "SIGN_IN_KEY_REGISTERED", (keystoreFile != null).toString())
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (keystoreFile != null) signingConfig = signingConfigs.getByName("release")
        }
    }
    testOptions {
        unitTests.isIncludeAndroidResources = true
        execution = "ANDROIDX_TEST_ORCHESTRATOR"
        managedDevices {
            localDevices {
                create("atdPixel") {
                    device = "Pixel 6"
                    // The newest Automated Test Device image; minSdk is 31.
                    apiLevel = 36
                    systemImageSource = "aosp-atd"
                }
            }
        }
    }
}

dependencies {
    implementation(project(":ui:shell"))
    implementation(project(":feature:monitor"))
    implementation(project(":feature:ear"))
    implementation(project(":feature:onboarding"))
    implementation(project(":feature:practice"))
    implementation(project(":feature:lesson"))
    implementation(project(":feature:settings"))
    implementation(project(":feature:songs"))
    implementation(project(":feature:progress"))
    implementation(project(":feature:today"))
    implementation(project(":engine"))
    implementation(project(":platform:android-midi"))
    implementation(project(":platform:android-audio"))
    implementation(project(":platform:android-network"))
    implementation(project(":platform:storage"))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.work.runtime)
    implementation(libs.koin.android)
    implementation(libs.koin.androidx.compose)

    testImplementation(libs.junit4)
    testImplementation(libs.robolectric)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(kotlin("test"))
    testImplementation(project(":testing"))

    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.rules)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.junit4)
    androidTestUtil(libs.androidx.test.orchestrator)
    androidTestUtil(libs.androidx.test.services)
}

// Robolectric downloads its Android framework jar at test time, outside Gradle (no caching, no repository
// settings). Resolve it through Gradle instead and run Robolectric offline against that copy, kept under the Gradle
// user home (a space in the checkout path breaks Robolectric's native loader), as feature/monitor does.
val robolectricSdk by configurations.creating
dependencies { robolectricSdk(libs.robolectric.android.all) }
val robolectricSdkDir =
    layout.dir(
        provider {
            gradle.gradleUserHomeDir.resolve("piano-anchor/robolectric-sdk/${project.name}")
        },
    )
val syncRobolectricSdk =
    tasks.register<Sync>("syncRobolectricSdk") {
        from(robolectricSdk)
        into(robolectricSdkDir)
    }
tasks.withType<Test>().configureEach {
    dependsOn(syncRobolectricSdk)
    inputs.files(syncRobolectricSdk).withPropertyName("robolectricSdk").withPathSensitivity(PathSensitivity.NAME_ONLY)
    jvmArgs(
        "--add-opens=java.base/java.io=ALL-UNNAMED",
        "--add-exports=java.base/jdk.internal.access=ALL-UNNAMED",
        "--enable-native-access=ALL-UNNAMED",
    )
    systemProperty("robolectric.offline", "true")
    systemProperty("robolectric.dependency.dir", robolectricSdkDir.get().asFile.absolutePath)
}
