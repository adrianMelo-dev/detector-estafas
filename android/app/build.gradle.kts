plugins {
    id("com.android.application")
}

android {
    namespace = "mx.tecnm.detectorestafas"
    compileSdk = 35

    defaultConfig {
        applicationId = "mx.tecnm.detectorestafas"
        minSdk = 29          // Android 10: rol para revisar llamadas
        targetSdk = 34
        versionCode = 2
        versionName = "2.0"
    }

    // Llave de depuración fija: así cada APK nuevo se instala encima del anterior.
    signingConfigs {
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
}
