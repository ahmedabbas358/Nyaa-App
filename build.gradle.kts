plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.hilt) apply false
    alias(libs.plugins.ksp) apply false
}

tasks.register("clean", Delete::class) {
    delete(rootProject.layout.buildDirectory)
}

val customBuildTools = providers.gradleProperty("overrideBuildTools").orNull
if (!customBuildTools.isNullOrBlank()) {
    subprojects {
        plugins.withId("com.android.application") {
            extensions.findByName("android")?.let { ext ->
                ext.javaClass.getMethod("setBuildToolsVersion", String::class.java)
                    .invoke(ext, customBuildTools)
            }
        }
        plugins.withId("com.android.library") {
            extensions.findByName("android")?.let { ext ->
                ext.javaClass.getMethod("setBuildToolsVersion", String::class.java)
                    .invoke(ext, customBuildTools)
            }
        }
    }
}
