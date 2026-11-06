pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven("https://devrepo.kakao.com/nexus/repository/kakaomap-releases/")
    }
}
rootProject.name = "dasi-siheung-android"
include(":app", ":core-ui", ":core-data", ":feature-auth", ":feature-common", ":feature-provider", ":feature-activity", ":feature-community", ":feature-explore")
// Reviewed provider source assembled locally; shared integration/main remain unchanged.
