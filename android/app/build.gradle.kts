import java.util.Properties

plugins {
    id("com.android.application")
    // The Flutter Gradle Plugin must be applied after the Android and Kotlin Gradle plugins.
    id("dev.flutter.flutter-gradle-plugin")
}

// The release key, never checked in. See README.md.
val keys = Properties().apply {
    rootProject.file("key.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}

// The speech engine (native/engine), built with cargo for the processors Flutter builds for.
val engineLibs = layout.buildDirectory.dir("engine").get().asFile
val engineTargets = mapOf(
    "android-arm64" to ("arm64-v8a" to "aarch64-linux-android"),
    "android-x64" to ("x86_64" to "x86_64-linux-android"),
).filterKeys { it in ((findProperty("target-platform") as String?)?.split(',') ?: listOf("android-arm64", "android-x64")) }

android {
    namespace = "com.infiniteants.keyless"
    compileSdk = flutter.compileSdkVersion
    ndkVersion = flutter.ndkVersion

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    defaultConfig {
        applicationId = "com.infiniteants.keyless"
        minSdk = 30
        targetSdk = flutter.targetSdkVersion
        // Uses the version code from pubspec.yaml. When using split APKs, 1000 * ABI_VERSION
        // is added automatically by Flutter. (https://developer.android.com/studio/build/configure-apk-splits#configure-APK-versions)
        // You can force using the value of versionCode by specifying the `-P force-version-code-ignoring-abi=true`
        // flag during build.
        versionCode = flutter.versionCode
        versionName = flutter.versionName
    }

    signingConfigs {
        if (!keys.isEmpty) {
            create("release") {
                storeFile = rootProject.file(keys.getProperty("storeFile"))
                storePassword = keys.getProperty("password")
                keyAlias = "keyless"
                keyPassword = keys.getProperty("password")
            }
        }
    }

    sourceSets.getByName("main").jniLibs.setSrcDirs(engineTargets.keys.map { engineLibs.resolve(it) })
    // The speech engine is 64-bit only, so a 32-bit phone must not be offered the app.
    packaging { jniLibs.excludes += "lib/armeabi-v7a/**" }

    // Already compressed; storing them as they are lets the app stream them out.
    androidResources { noCompress += "packed" }

    testOptions { unitTests.isIncludeAndroidResources = true }

    buildTypes {
        release {
            signingConfig = signingConfigs.getByName(if (keys.isEmpty) "debug" else "release")
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17
    }
}

flutter {
    source = "../.."
}

val buildEngine = tasks.register("buildEngine")
for ((platform, names) in engineTargets) {
    val (abi, target) = names
    val cargo = tasks.register<Exec>("buildEngine-$abi") {
        val native = rootProject.file("../native")
        val out = native.resolve("target/android")
        val windows = System.getProperty("os.name").startsWith("Windows")
        val clang = android.ndkDirectory.resolve("toolchains/llvm/prebuilt").listFiles()!!.first { it.isDirectory }
            .resolve(if (windows) "bin/clang.exe" else "bin/clang")
        val env = "CARGO_TARGET_" + target.uppercase().replace('-', '_')
        workingDir = native
        environment(env + "_LINKER", clang.path)
        environment(env + "_RUSTFLAGS", "-C link-arg=--target=${target}30 -C link-arg=-Wl,-z,max-page-size=16384")
        // cargo itself knows when there is nothing to do.
        commandLine("cargo", "build", "--release", "--lib", "--target", target, "--target-dir", out.path)
        val lib = engineLibs.resolve("$platform/$abi/libkeyless_engine.so")
        doLast { out.resolve("$target/release/libkeyless_engine.so").copyTo(lib, overwrite = true) }
    }
    buildEngine.configure { dependsOn(cargo) }
}
tasks.matching { it.name.startsWith("merge") && it.name.endsWith("JniLibFolders") }.configureEach { dependsOn(buildEngine) }

dependencies {
    implementation("com.google.android.play:app-update:2.1.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.16")
}
