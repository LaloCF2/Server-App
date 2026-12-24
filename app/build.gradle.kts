plugins { id("com.android.application"); kotlin("android") }

android {
    namespace = "com.lalocf.nimbo"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.lalocf.nimbo"
        minSdk = 26
        targetSdk = 34
        versionCode = 2
        versionName = "0.2.0"
    }
    signingConfigs {
        System.getenv("NIMBO_LLAVE")?.let { ruta ->
            create("nimbo") {
                storeFile = file(ruta); storeType = "PKCS12"; keyAlias = "nimbo"
                storePassword = System.getenv("NIMBO_CLAVE"); keyPassword = System.getenv("NIMBO_CLAVE")
            }
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("nimbo") ?: signingConfigs.getByName("debug")
        }
    }
    buildFeatures { buildConfig = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
    lint { abortOnError = false; checkReleaseBuilds = false }
}
dependencies {
    implementation(project(":core"))
    implementation("androidx.core:core:1.13.1")
}
