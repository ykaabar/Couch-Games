// Le plugin Android n'est chargé qu'avec un SDK (voir settings.gradle.kts).
buildscript {
    if (findProject(":app") != null) {
        repositories { google(); mavenCentral() }
        dependencies { classpath("com.android.tools.build:gradle:8.7.3") }
    }
}

plugins {
    kotlin("jvm") version "2.0.21" apply false
    kotlin("plugin.serialization") version "2.0.21" apply false
}
