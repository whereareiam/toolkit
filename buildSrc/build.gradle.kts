plugins {
    `kotlin-dsl`
}

repositories {
    gradlePluginPortal()
}

// Toolkit versions itself with its own versioning plugin: the same sources, compiled for this build.
sourceSets.main {
    kotlin.srcDir("../plugins/versioning/src/main/kotlin")
}

gradlePlugin {
    plugins {
        create("toolkitVersioning") {
            id = "me.whereareiam.toolkit.versioning"
            implementationClass = "me.whereareiam.toolkit.versioning.ToolkitVersioningPlugin"
        }
    }
}
