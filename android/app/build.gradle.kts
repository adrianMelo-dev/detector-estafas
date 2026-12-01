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
        versionCode = 1
        versionName = "1.0"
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
