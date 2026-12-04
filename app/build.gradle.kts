import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter

// Release artifacts are named by build day and iteration (Cinema<ddMMyy>v<iteration>.apk)
// so successive builds never overwrite each other. Bump -PcinemaIteration per release;
// -PallAbis=true adds the emulator suffix and drops the 32-bit ABI filter for that build.
val iteration = providers.gradleProperty("cinemaIteration").orElse("12.135").get()
val allAbis = providers.gradleProperty("allAbis").map(String::toBoolean).getOrElse(false)
val buildDay = LocalDate.now().format(DateTimeFormatter.ofPattern("ddMMyy"))
val artifactName = "Cinema${buildDay}v$iteration" + if (allAbis) "-allabis" else ""
// Release tags are v<iteration>; keep versionCode monotonic so the installer
// accepts an in-app update over the previous build.
val versionCodeValue = iteration.split('.').mapNotNull(String::toIntOrNull).let { parts ->
    if (parts.isEmpty()) 1 else parts[0] * 10_000 + (parts.getOrNull(1) ?: 0)
}

// A release APK must be signed by the key that signed every published release.
// release.yml restores it from the CINEMA_KEYSTORE_BASE64 secret into
// CINEMA_KEYSTORE_FILE before building. Nothing here falls back to a keystore
// generated on the build machine: an APK signed by one looks valid but Android
// refuses to install it over an existing app.
val releaseKeystorePath = System.getenv("CINEMA_KEYSTORE_FILE")?.trim().orEmpty()
val releaseKeystorePassword = System.getenv("CINEMA_KEYSTORE_PASSWORD")?.trim().orEmpty()
val releaseKeyAlias = System.getenv("CINEMA_KEY_ALIAS")?.trim().orEmpty()
val releaseKeyPassword = System.getenv("CINEMA_KEY_PASSWORD")?.trim().orEmpty()

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.streamline.cinema"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.streamline.cinema"
        minSdk = 23
        targetSdk = 35
        versionCode = versionCodeValue
        versionName = iteration
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // The updater compares the installed iteration with the latest GitHub
        // release tag and downloads the same ABI flavor that is installed.
        buildConfigField("String", "ITERATION", "\"$iteration\"")
        buildConfigField("boolean", "ALL_ABIS", allAbis.toString())

        if (!allAbis) {
            ndk {
                abiFilters += "armeabi-v7a"
            }
        }
        resourceConfigurations += listOf("en")
    }

    signingConfigs {
        create("release") {
            // Only the original key signs a release; verifyReleaseKeystore fails
            // the build when it has not been supplied.
            if (releaseKeystorePath.isNotEmpty()) {
                storeFile = file(releaseKeystorePath)
                storePassword = releaseKeystorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword.ifEmpty { releaseKeystorePassword }
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("release")
        }
    }

    testOptions {
        // Proxy tests exercise logging paths without an Android runtime.
        unitTests.isReturnDefaultValues = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += setOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "/META-INF/DEPENDENCIES",
                "/META-INF/LICENSE*",
                "/META-INF/NOTICE*"
            )
        }
        jniLibs {
            // libVLC and libmpv each ship their own libc++_shared; both are the
            // same upstream runtime, so one copy is enough for the APK.
            pickFirsts += "**/libc++_shared.so"
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
        freeCompilerArgs.add("-Xjvm-default=all")
    }
}

val copyReleaseArtifact by tasks.registering {
    description = "Copies the signed release APK to the workspace root as $artifactName.apk"
    group = "build"
    val apkDir = layout.buildDirectory.dir("outputs/apk/release")
    val destination = rootProject.layout.projectDirectory.file("$artifactName.apk")
    doLast {
        val apk = apkDir.get().asFile.listFiles()
            ?.singleOrNull { it.isFile && it.extension == "apk" }
            ?: error("Expected exactly one release APK in ${apkDir.get()}")
        apk.copyTo(destination.asFile, overwrite = true)
        println("Named release artifact: ${destination.asFile}")
    }
}

// The pin is read from release-config.json, the file the release gate checks, so
// this refusal cannot name a digest the gate would not enforce.
val pinnedCertificates: List<String> = run {
    val config = groovy.json.JsonSlurper().parse(rootProject.file("release-config.json")) as? Map<*, *>
    val signing = config?.get("signing") as? Map<*, *>
    (signing?.get("certificateSha256") as? List<*>)?.mapNotNull { it?.toString() } ?: emptyList()
}

// Refuse a release build that has no original keystore. Signing with anything
// generated on this machine would produce an APK the installer rejects with a
// package-conflict error, so the build stops with what to supply instead.
val verifyReleaseKeystore by tasks.registering {
    description = "Refuses a release build without the keystore that signed the published releases."
    group = "verification"
    doLast {
        val path = System.getenv("CINEMA_KEYSTORE_FILE")?.trim().orEmpty()
        check(path.isNotEmpty()) {
            "No release keystore: set CINEMA_KEYSTORE_FILE to the keystore that signed the " +
                "published releases (certificate ${pinnedCertificates.joinToString(", ")}, pinned in " +
                "release-config.json), plus CINEMA_KEYSTORE_PASSWORD, CINEMA_KEY_ALIAS and " +
                "CINEMA_KEY_PASSWORD. A key generated on this machine cannot install over an existing app."
        }
        check(File(path).isFile) {
            "CINEMA_KEYSTORE_FILE points at $path, which does not exist."
        }
        check(!System.getenv("CINEMA_KEYSTORE_PASSWORD").isNullOrBlank()) {
            "CINEMA_KEYSTORE_PASSWORD is not set for $path."
        }
        check(!System.getenv("CINEMA_KEY_ALIAS").isNullOrBlank()) {
            "CINEMA_KEY_ALIAS is not set for $path."
        }
    }
}

tasks.matching { it.name == "assembleRelease" }.configureEach {
    dependsOn(verifyReleaseKeystore)
    finalizedBy(copyReleaseArtifact)
}

// Live-network checks are named *LiveTest and stay out of the offline unit suite;
// `integrationTest` runs exactly those against the real services on demand.
tasks.withType<Test>().configureEach {
    if (name.startsWith("test") && name.endsWith("UnitTest")) {
        filter { excludeTestsMatching("*LiveTest") }
    }
}

val integrationTest by tasks.registering(Test::class) {
    description = "Runs *LiveTest checks against external services (excluded from the unit suite)."
    group = "verification"
    dependsOn("assembleDebugUnitTest")
    val unitTest = tasks.named<Test>("testDebugUnitTest").get()
    testClassesDirs = unitTest.testClassesDirs
    classpath = unitTest.classpath
    filter { includeTestsMatching("*LiveTest") }
    outputs.upToDateWhen { false }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.05.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.compose.material3:material3")

    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.11.0")
    implementation("androidx.core:core-ktx:1.19.1")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")

    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.squareup.retrofit2:retrofit:2.12.0")
    implementation("com.squareup.retrofit2:converter-gson:2.12.0")

    implementation("androidx.media3:media3-exoplayer:1.11.1")
    implementation("androidx.media3:media3-exoplayer-hls:1.11.1")
    implementation("androidx.media3:media3-exoplayer-dash:1.11.1")
    implementation("androidx.media3:media3-exoplayer-smoothstreaming:1.11.1")
    implementation("androidx.media3:media3-ui:1.11.1")
    implementation("androidx.media3:media3-datasource-okhttp:1.11.1")
    // Jellyfin's FFmpeg extension: AC-3, E-AC-3, DTS/TrueHD and HEVC/AV1 software
    // decoding. DefaultRenderersFactory loads androidx.media3.decoder.ffmpeg
    // reflectively, so this AAR is the only FFmpeg copy on the classpath. Its
    // decoders have not changed API since Media3 1.9; the 1.11.1 modules above
    // win dependency resolution and stay source-compatible with these classes.
    implementation("org.jellyfin.media3:media3-ffmpeg-decoder:1.9.0+1")

    // Additional playback engines behind the same Media3 facade. libVLC is the
    // packet-loss recovery profile; libmpv drives mpv directly for containers
    // and streams Media3 refuses. Both bundle all four Android ABIs.
    implementation("org.videolan.android:libvlc-all:3.7.7")
    implementation("dev.jdtech.mpv:libmpv:1.0.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.2")

    androidTestImplementation("androidx.test:runner:1.7.0")
    androidTestImplementation("androidx.test:core:1.7.0")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
}
