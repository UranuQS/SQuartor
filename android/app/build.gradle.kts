import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

// ---------------------------------------------------------------------------
// Release signing
// 优先读取 CI 环境变量，其次读取仓库根目录的 key.properties（本地开发用，已被 git 忽略）。
// 两者都不存在时回退到 debug 签名，保证 clone 后可直接构建。
// ---------------------------------------------------------------------------
val signingProps = Properties().apply {
    val f = rootProject.file("key.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

fun signValue(envKey: String, propKey: String): String? =
    System.getenv(envKey)?.takeIf { it.isNotBlank() }
        ?: signingProps.getProperty(propKey)?.takeIf { it.isNotBlank() }

val releaseStoreFile = signValue("SQUARTOR_STORE_FILE", "storeFile")
val releaseStorePassword = signValue("SQUARTOR_STORE_PASSWORD", "storePassword")
val releaseKeyAlias = signValue("SQUARTOR_KEY_ALIAS", "keyAlias")
val releaseKeyPassword = signValue("SQUARTOR_KEY_PASSWORD", "keyPassword")
val hasReleaseSigning = listOf(releaseStoreFile, releaseStorePassword, releaseKeyAlias, releaseKeyPassword)
    .all { it != null }
val fastDev = System.getenv("CI") != "true" &&
    (providers.gradleProperty("squartor.fastDev").orNull.equals("true", ignoreCase = true) ||
        System.getenv("SQUARTOR_FAST_DEV").equals("true", ignoreCase = true))

android {
    namespace = "com.squartor.reader"
    compileSdk = 37

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all { test ->
                test.maxHeapSize = "2048m"
                test.jvmArgs("-XX:MaxMetaspaceSize=768m")
                if (System.getenv("CI") == "true") {
                    test.maxParallelForks = 1
                    test.forkEvery = 3L
                } else {
                    test.maxParallelForks = 2
                    test.forkEvery = 12L
                }
                test.testLogging {
                    exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
                    showExceptions = true
                    showCauses = true
                    showStackTraces = true
                }
            }
        }
    }

    defaultConfig {
        applicationId = "com.squartor.reader"
        minSdk = 26
        targetSdk = 36
        versionCode = 7
        versionName = "1.1.2"
    }

    signingConfigs {
        if (hasReleaseSigning) {
            maybeCreate("release").apply {
                storeFile = file(releaseStoreFile!!)
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = !fastDev
            isShrinkResources = !fastDev
            ndk {
                if (fastDev) {
                    abiFilters += listOf("arm64-v8a")
                } else {
                    abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64")
                }
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            // 有正式密钥就用正式密钥，保证每次发版签名指纹一致、可覆盖升级；
            // 没有则回退 debug，仅用于本地调试。
            signingConfig = if (hasReleaseSigning) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
        }
        // 本地快速真机迭代专用变体：保留正式签名与非调试运行态，跳过 R8/LintVital/ArtProfile 且仅打 arm64-v8a，
        // 无需改动 gradle.properties 即可秒级覆装；正式发版与最终验收统一走 release。
        create("devRelease") {
            initWith(getByName("release"))
            isMinifyEnabled = false
            isShrinkResources = false
            matchingFallbacks += listOf("release")
            ndk {
                abiFilters.clear()
                abiFilters += listOf("arm64-v8a")
            }
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2026.09.00")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.10.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.documentfile:documentfile:1.0.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.1")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jsoup:jsoup:1.18.3")
    implementation("io.github.dokar3:quickjs-kt:1.0.18")
    implementation("io.github.itshedimisawi:vitro:0.1.0")
    implementation("io.github.kyant0:backdrop:2.0.1")

    testImplementation(composeBom)
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.1")
    testImplementation("org.json:json:20240303")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}

configurations.matching { it.name.endsWith("UnitTestRuntimeClasspath") || it.name.endsWith("UnitTestCompileClasspath") }.configureEach {
    resolutionStrategy.dependencySubstitution {
        substitute(module("io.github.dokar3:quickjs-kt-android"))
            .using(module("io.github.dokar3:quickjs-kt-jvm:1.0.18"))
    }
}

tasks.matching { it.name.contains("AarMetadata") }.configureEach {
    enabled = false
}

tasks.matching {
    val n = it.name
    val isDevRelease = n.contains("DevRelease", ignoreCase = true)
    val skipForFast = fastDev && n.contains("Release", ignoreCase = true)
    (isDevRelease || skipForFast) && (
        n.contains("lintVital", ignoreCase = true) ||
            n.contains("ArtProfile", ignoreCase = true)
        )
}.configureEach {
    enabled = false
}
