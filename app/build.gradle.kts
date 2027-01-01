import groovy.json.JsonSlurper
import java.security.KeyStore
import java.security.MessageDigest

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

val debugSecurePush = providers.gradleProperty("jaanifySecurePush").map { it.equals("true", ignoreCase = true) }.orElse(false)
val debugNativeCalls = providers.gradleProperty("jaanifyNativeCalls").map { it.equals("true", ignoreCase = true) }.orElse(false)
val debugAppCheck = providers.gradleProperty("jaanifyDebugAppCheck")
    .map { it.equals("true", ignoreCase = true) }.orElse(false)

// Release inputs are supplied privately by the local release operator or CI.
// Debug builds remain runnable without access to production credentials.
val uploadStore = providers.environmentVariable("ANDROID_KEYSTORE_PATH").orNull
val uploadStorePassword = providers.environmentVariable("ANDROID_KEYSTORE_PASSWORD").orNull
val uploadAlias = providers.environmentVariable("ANDROID_KEY_ALIAS").orNull
val uploadKeyPassword = providers.environmentVariable("ANDROID_KEY_PASSWORD").orNull
val hasUploadSigning = listOf(uploadStore, uploadStorePassword, uploadAlias, uploadKeyPassword)
    .all { !it.isNullOrBlank() }
val requestedVersionCode = providers.gradleProperty("jaanifyVersionCode").orNull?.toIntOrNull()
val previousPlayVersionCode = providers.gradleProperty("jaanifyPreviousVersionCode").orNull?.toIntOrNull()
val releaseVersionName = providers.gradleProperty("jaanifyVersionName").orElse("2.0.0")
val expectedUploadSha1 = providers.gradleProperty("jaanifyExpectedUploadSha1").orNull
val productionFirebaseProject = "jaanify-prod"

// A debug APK is sideloaded to one device, so do not ship every CPU's copy
// of the Agora native libraries by default. Production bundles retain all ABIs.
val debugAbi = providers.gradleProperty("jaanifyDebugAbi").orElse("arm64-v8a").get()
val supportedDebugAbis = setOf("arm64-v8a", "armeabi-v7a", "x86", "x86_64", "all")
require(debugAbi in supportedDebugAbis) {
    "Unsupported jaanifyDebugAbi: $debugAbi. Choose one of: ${supportedDebugAbis.sorted().joinToString()}."
}

android {
    namespace = "com.jaanify.app"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.jaanify.app"
        minSdk = 27
        targetSdk = 36
        versionCode = requestedVersionCode?.takeIf { it > 0 } ?: 1
        versionName = releaseVersionName.get()
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("boolean", "FORCE_RECAPTCHA_FOR_TESTING", "false")
        buildConfigField("boolean", "DEBUG_APP_CHECK", "false")
        buildConfigField("boolean", "NATIVE_CALLS_ENABLED", "false")
        buildConfigField("boolean", "NATIVE_SECURE_PUSH", "false")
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
    if (hasUploadSigning) {
        signingConfigs.create("release") {
            storeFile = file(uploadStore!!)
            storePassword = uploadStorePassword
            keyAlias = uploadAlias
            keyPassword = uploadKeyPassword
        }
    }
    buildTypes {
        getByName("release") {
            if (hasUploadSigning) signingConfig = signingConfigs.getByName("release")
            // Embed available native function symbols in release AABs for Play crash diagnostics.
            ndk { debugSymbolLevel = "SYMBOL_TABLE" }
        }
        getByName("debug") {
            if (debugAbi != "all") ndk { abiFilters.add(debugAbi) }
            buildConfigField("boolean", "FORCE_RECAPTCHA_FOR_TESTING", forceRecaptchaForDebug.get().toString())
            buildConfigField("boolean", "DEBUG_APP_CHECK", debugAppCheck.get().toString())
            buildConfigField("boolean", "NATIVE_CALLS_ENABLED", debugNativeCalls.get().toString())
            buildConfigField("boolean", "NATIVE_SECURE_PUSH", debugSecurePush.get().toString())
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
    implementation("com.google.firebase:firebase-functions")
    implementation("io.agora.rtc:full-sdk:4.7.0")
    implementation("com.google.firebase:firebase-appcheck-playintegrity")
    debugImplementation("com.google.firebase:firebase-appcheck-debug")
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

// Release builds fail closed: explicitly select the production project and
// verify the registered upload certificate and a monotonically increasing version.
val verifyReleaseInputs by tasks.registering {
    group = "verification"
    description = "Verify production Firebase identity, version and original upload signing key before building."
    doLast {
        check(firebaseConfigPresent) { "Place the jaanify-prod google-services.json in app/ before building a release." }
        val config = JsonSlurper().parse(file("google-services.json")) as Map<*, *>
        val projectId = (config["project_info"] as? Map<*, *>)?.get("project_id")
        check(projectId == productionFirebaseProject) { "Release requires Firebase project jaanify-prod. Download the correct config." }
        val clients = config["client"] as? List<*> ?: emptyList<Any>()
        check(clients.any {
            val info = (it as? Map<*, *>)?.get("client_info") as? Map<*, *>
            (info?.get("android_client_info") as? Map<*, *>)?.get("package_name") == "com.jaanify.app"
        }) { "Firebase config must contain Android app com.jaanify.app." }
        check(requestedVersionCode != null && previousPlayVersionCode != null &&
            previousPlayVersionCode >= 0 && requestedVersionCode > previousPlayVersionCode &&
            requestedVersionCode <= 2100000000) {
            "Provide -PjaanifyVersionCode and -PjaanifyPreviousVersionCode (highest version in Play Console). New code must be higher."
        }
        check(releaseVersionName.get().isNotBlank()) { "Release version name cannot be blank." }
        check(hasUploadSigning) { "Set ANDROID_KEYSTORE_PATH, ANDROID_KEYSTORE_PASSWORD, ANDROID_KEY_ALIAS and ANDROID_KEY_PASSWORD privately." }
        val expected = expectedUploadSha1?.replace(":", "")?.uppercase()
        check(expected != null && expected.matches(Regex("[0-9A-F]{40}"))) {
            "Supply -PjaanifyExpectedUploadSha1 using the Upload key certificate SHA-1 in Play Console."
        }
        val keyFile = file(uploadStore!!)
        check(keyFile.isFile) { "The release upload keystore does not exist." }
        val keyStore = try {
            KeyStore.getInstance(keyFile, uploadStorePassword!!.toCharArray())
        } catch (e: java.io.IOException) {
            throw GradleException("Cannot open the original upload keystore. Check its file path and keystore password; do not generate a replacement key.", e)
        }
        check(keyStore.isKeyEntry(uploadAlias!!)) { "The configured upload alias is not a private-key entry. Check the original alias." }
        val privateKey = try {
            keyStore.getKey(uploadAlias, uploadKeyPassword!!.toCharArray())
        } catch (e: java.security.UnrecoverableKeyException) {
            throw GradleException("The upload private-key password is incorrect. The keystore password and key password may be different.", e)
        }
        check(privateKey is java.security.PrivateKey) { "The configured upload alias does not contain a private key." }
        val certificate = keyStore.getCertificate(uploadAlias)
            ?: error("No certificate exists for the configured upload alias.")
        val actual = MessageDigest.getInstance("SHA-1").digest(certificate.encoded)
            .joinToString("") { "%02X".format(it.toInt() and 0xff) }
        check(actual == expected) {
            "Upload signing certificate does not match the explicitly supplied Play Console fingerprint. Stop and verify the original key."
        }
    }
}

// Preserve fail-closed signing verification for every release build.
tasks.matching { it.name == "preReleaseBuild" }.configureEach {
    dependsOn(verifyReleaseInputs)
}
