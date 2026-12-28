plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.andresp.aiultra"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.andresp.aiultra"
        minSdk = 29
        targetSdk = 35
        versionCode = 6
        versionName = "1.2.3"
    }

    signingConfigs {
        // Clave de PRUEBA incluida para que el APK se pueda instalar y actualizar.
        // Cámbiala por una clave privada tuya antes de publicar en una tienda.
        create("prueba") {
            storeFile = file("prueba.p12")
            storeType = "PKCS12"
            storePassword = "android"
            keyAlias = "prueba"
            keyPassword = "android"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("prueba")
            applicationIdSuffix = ".debug"
        }
        release {
            signingConfig = signingConfigs.getByName("prueba")
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    packaging {
        resources.excludes += setOf("META-INF/versions/9/OSGI-INF/MANIFEST.MF", "META-INF/DEPENDENCIES", "META-INF/LICENSE*", "META-INF/NOTICE*")
    }
    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.animation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.service)
    implementation(libs.androidx.savedstate)
    implementation(libs.androidx.datastore)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.kotlinx.coroutines.android)
    implementation(project(":libadb"))
    implementation(libs.conscrypt)
    implementation(libs.bouncycastle.pkix)
    testImplementation(libs.junit)
}
