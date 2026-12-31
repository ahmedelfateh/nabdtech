pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement { repositories { google(); mavenCentral() } }
rootProject.name = "Nabd"
include(":core", ":shared", ":androidApp", ":desktopApp", ":chromeExtension")
