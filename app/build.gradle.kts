plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}
// Firebase configuration is local and excluded from this public repository.
val firebaseConfigPresent = file("google-services.json").isFile
if (firebaseConfigPresent) apply(plugin = "com.google.gms.google-services")
val forceRecaptchaForDebug = providers.gradleProperty("jaanifyForceRecaptcha")
    .map { it.equals("true", ignoreCase = true) }.orElse(false)

android {
    namespace = "com.jaanify.app"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.jaanify.app"
        minSdk = 27
        targetSdk = 36
        versionCode = 1
        versionName = "2.0.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("boolean", "FORCE_RECAPTCHA_FOR_TESTING", "false")
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    // Optional workstation-specific key for Firebase testing. CI and other
    // developers retain the standard Android debug key if it is absent.
    val dedicatedDebugKey = file("${System.getProperty("user.home")}/.android/jaanify-v2-debug.jks")
    if (dedicatedDebugKey.isFile) {
        signingConfigs.getByName("debug").apply {
            storeFile = dedicatedDebugKey
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }
    buildTypes {
        getByName("debug") {
            buildConfigField("boolean", "FORCE_RECAPTCHA_FOR_TESTING", forceRecaptchaForDebug.get().toString())
        }
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}
kotlin { jvmToolchain(17) }
dependencies {
    // BoM 35.x includes Auth 25.x with Kotlin 2.4 metadata; keep Kotlin 2.2/KMP compatible.
    implementation(platform("com.google.firebase:firebase-bom:34.19.0"))
    implementation("com.google.firebase:firebase-auth")
    implementation("com.google.firebase:firebase-firestore")
    implementation("com.google.firebase:firebase-messaging")
    implementation("androidx.credentials:credentials:1.3.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.3.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.10.2")
    implementation(project(":shared"))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.splashscreen)
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
}

// A release must never ship without an explicitly selected Firebase project.
tasks.matching { it.name == "preReleaseBuild" }.configureEach {
    doFirst { check(firebaseConfigPresent) { "Place google-services.json in app/ before building a release." } }
}
