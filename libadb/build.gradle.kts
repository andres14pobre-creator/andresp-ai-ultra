// Copia de https://github.com/MuntashirAkon/libadb-android 3.1.1 (GPL-3.0-or-later OR Apache-2.0).
// Cambios propios, en AdbConnection.open y AdbStream: ver README.md de esta carpeta.
plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "io.github.muntashirakon.adb"
    compileSdk = 36
    defaultConfig { minSdk = 29 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation("androidx.annotation:annotation:1.9.1")
    implementation("org.bouncycastle:bcprov-jdk15to18:1.87")
    implementation("com.github.MuntashirAkon.spake2-java:spake2-java:3.0.0")
}
