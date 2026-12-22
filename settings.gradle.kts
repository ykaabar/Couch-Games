pluginManagement {
    repositories {
        gradlePluginPortal()
        google { content { includeGroupByRegex("(com\\.android|com\\.google\\.testing|androidx).*") } }
        mavenCentral()
    }
}
dependencyResolutionManagement {
    repositories {
        mavenCentral()
        google { content { includeGroupByRegex("(com\\.android|com\\.google\\.testing|androidx).*") } }
    }
}

rootProject.name = "couch-games"
include(":engine", ":server")

// Le module Android n'est chargé que si un SDK est installé :
// on peut ainsi développer et tester le jeu sur PC sans Android.
val hasSdk = System.getenv("ANDROID_HOME") != null ||
    file("local.properties").let { it.exists() && "sdk.dir" in it.readText() }
if (hasSdk) include(":app")
