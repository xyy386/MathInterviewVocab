pluginManagement { repositories { mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement {
    repositories {
        mavenCentral()
        // Tink 依赖的 androidx.annotation 只发布在 Google Maven；仅放行该组，其余仍只来自 Maven Central。
        google { content { includeGroup("androidx.annotation") } }
    }
}
rootProject.name = "MathVocabularyLogicTests"
