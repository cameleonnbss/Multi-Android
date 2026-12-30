pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement { repositories { google(); mavenCentral() } }
rootProject.name = "multi-android"
include(":shared", ":app", ":aemu", ":idroid", ":idroid-hiddenapi")
