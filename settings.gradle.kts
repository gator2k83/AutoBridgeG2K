pluginManagement {
    repositories { google { content { includeGroupByRegex("com\\.android.*"); includeGroupByRegex("androidx.*"); includeGroupByRegex("com\\.google.*") } }; mavenCentral(); gradlePluginPortal() }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    // Google's repository only for Google's groups: nothing else can be served from it by mistake.
    repositories { google { content { includeGroupByRegex("com\\.android.*"); includeGroupByRegex("androidx.*"); includeGroupByRegex("com\\.google.*") } }; mavenCentral() }
}
rootProject.name = "AutoBridge"
include(":app")
include(":phone")
