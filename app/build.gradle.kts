plugins {
    id("com.android.application")
    kotlin("android")
}

android {
    namespace = "petitbac.app"
    compileSdk = 34
    defaultConfig {
        applicationId = "petitbac.app"
        minSdk = 26
        targetSdk = 34
        versionCode = 2
        versionName = "1.1"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    kotlinOptions { jvmTarget = "11" }
    packaging { resources.excludes += setOf("META-INF/INDEX.LIST", "META-INF/*.md", "META-INF/LICENSE*", "META-INF/NOTICE*", "META-INF/io.netty.*") }
}

dependencies { implementation(project(":server")) }
