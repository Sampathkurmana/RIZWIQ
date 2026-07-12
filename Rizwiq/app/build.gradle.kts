plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.google.services)
}

android {
    namespace = "com.example.xshield"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.example.xshield"
        minSdk = 24
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    packaging {
        jniLibs {
            useLegacyPackaging = true
        }
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)

    // Firebase — reads child device data from Firestore
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.firestore)
    implementation(libs.firebase.auth)
    implementation(libs.firebase.analytics)
    implementation(libs.firebase.database)
    implementation("com.google.firebase:firebase-messaging")

    // Retrofit & OkHttp
    implementation(libs.retrofit)
    implementation(libs.retrofit.converter.gson)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.coil.compose)
    
    // OSMDroid for native OpenStreetMap integration
    implementation("org.osmdroid:osmdroid-android:6.1.20")
    implementation("io.getstream:stream-webrtc-android:1.3.10")
    implementation("io.getstream:stream-webrtc-android-compose:1.3.10")
    implementation("androidx.graphics:graphics-path:1.1.0")
}

// Automatically build childagent APK and copy it to parent assets before building
tasks.register<Copy>("copyChildApk") {
    dependsOn(":childagent:assembleDebug")
    from(file("${project(":childagent").projectDir}/build/outputs/apk/debug/childagent-debug.apk"))
    rename { "childagent.apk" }
    into(file("src/main/assets"))
}

val copyFirebaseConfigs = tasks.register<Copy>("copyFirebaseConfigs") {
    from(projectDir)
    include("google-services1.json")
    include("google-services2.json")
    include("google-services3.json")
    include("google-services4.json")
    into(file("src/main/assets"))
}

tasks.named("preBuild") {
    dependsOn("copyChildApk")
    dependsOn(copyFirebaseConfigs)
}