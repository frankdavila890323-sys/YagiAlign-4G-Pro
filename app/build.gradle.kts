
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.frankdavila.yagialign4gpro"

    compileSdk = 35

    buildFeatures {
        buildConfig = true
    }

    val openCellIdKey = providers.gradleProperty("OPENCELLID_API_KEY").orElse("").get()

    defaultConfig {
        applicationId = "com.frankdavila.yagialign4gpro"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.1.0"

        buildConfigField(
            "String",
            "OPENCELLID_API_KEY",
            "\"${openCellIdKey}\""
        )
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}

// CORRECCIÓN: fuerza Java 17 en todas las tareas Java.
tasks.withType<org.gradle.api.tasks.compile.JavaCompile>().configureEach {
    sourceCompatibility = "17"
    targetCompatibility = "17"
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.webkit:webkit:1.12.1")
}
