plugins {
    id("com.android.application") version "9.2.1"
    id("org.jetbrains.kotlin.plugin.compose") version "2.3.10"
}

android {
    namespace = "com.cpflogger.app"
    compileSdk { version = release(37) { minorApiLevel = 0 } }
    defaultConfig {
        applicationId = "com.cpflogger.app"
        minSdk = 31
        targetSdk = 36
        val releaseVersion = providers.fileContents(rootProject.layout.projectDirectory.file("VERSION")).asText.get().trim()
        require(releaseVersion.matches(Regex("(0|[1-9][0-9]*)\\.(0|[1-9][0-9]{0,2})\\.(0|[1-9][0-9]{0,2})")))
        val (major, minor, patch) = releaseVersion.split('.').map(String::toLong)
        val code = major * 1_000_000 + minor * 1_000 + patch
        require(code in 1..2_100_000_000)
        versionCode = code.toInt()
        versionName = releaseVersion
    }
    sourceSets {
        getByName("main").assets.directories.add("../reference")
        getByName("main").assets.directories.add("../skills/builtin")
    }
    androidResources {
        ignoreAssetsPatterns += listOf("!好人松松-src", "!*.mp4", "!*.xlsx", "!*.srt", "!*Zone.Identifier*")
    }
    buildFeatures { compose = true }
    buildTypes {
        debug {
            val debugAbi = providers.gradleProperty("cpfDebugAbi").getOrElse("arm64-v8a")
            require(debugAbi in setOf("arm64-v8a", "x86_64"))
            ndk { abiFilters += debugAbi }
        }
        release {
            ndk { abiFilters += "arm64-v8a" }
            signingConfig = signingConfigs.getByName("debug")
        }
    }
}

dependencies {
    implementation("ai.koog:prompt-executor-openai-client:1.4.0")
    implementation("ai.koog:http-client-ktor:1.4.0")
    implementation("io.ktor:ktor-client-okhttp:3.3.3")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.camera:camera-camera2:1.5.3")
    implementation("androidx.camera:camera-view:1.5.3")
    implementation("androidx.camera:camera-lifecycle:1.5.3")
    implementation("androidx.compose.material3:material3:1.4.0")
    implementation("androidx.compose.material:material-icons-core:1.7.8")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.4")
    implementation("androidx.documentfile:documentfile:1.0.0")
    implementation("androidx.work:work-runtime-ktx:2.10.1")
    testImplementation("junit:junit:4.13.2")
}
