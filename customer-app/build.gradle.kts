plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}
android {
    namespace = "com.rdx.lock.customer"
    compileSdk = 36
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    val localPreview = System.getenv("RDX_LOCAL_PREVIEW") == "1"
    buildTypes.getByName("debug") {
        if (localPreview) applicationIdSuffix = ".local"
        resValue("bool", "rdx_local_preview", localPreview.toString())
        if (localPreview) {
            resValue("string", "rdx_firebase_key", "demo")
            resValue("string", "rdx_endpoint", "http://localhost:8081/rdx")
        }
    }
    buildTypes.getByName("release") { resValue("bool", "rdx_local_preview", "false") }
    defaultConfig {
        applicationId = "com.rdx.lock.customer"
        minSdk = 26
        targetSdk = 36
        versionCode = 2
        versionName = "0.1.1"
        resValue("string", "rdx_firebase_key", System.getenv("RDX_FIREBASE_API_KEY") ?: "")
        resValue("string", "rdx_endpoint", System.getenv("RDX_ENDPOINT") ?: "")
    }
    val signingFile = System.getenv("RDX_SIGNING_FILE")
    if (signingFile != null) {
        signingConfigs.create("production") {
            storeFile = rootProject.file(signingFile)
            storePassword = System.getenv("RDX_STORE_PASSWORD")
            keyAlias = System.getenv("RDX_KEY_ALIAS")
            keyPassword = System.getenv("RDX_KEY_PASSWORD")
        }
        buildTypes.getByName("release").signingConfig = signingConfigs.getByName("production")
    }
}
dependencies { implementation(project(":shared-core")) }

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }

dependencies {
    val localZxing = System.getenv("RDX_LOCAL_ZXING")
    implementation(if (localZxing == null) "com.google.zxing:core:3.5.3" else files(localZxing))
}
