plugins {
    `kotlin-dsl`
}

repositories {
    gradlePluginPortal()
}

// Toolkit versions itself with its own versioning plugin and runs its tests' builds with its own testkit plugin: the
// same sources, compiled for this build.
sourceSets.main {
    kotlin.srcDir("../plugins/testkit/src/main/kotlin")
    kotlin.srcDir("../plugins/versioning/src/main/kotlin")
}

gradlePlugin {
    plugins {
        create("toolkitTestkit") {
            id = "me.whereareiam.toolkit.testkit"
            implementationClass = "me.whereareiam.toolkit.testkit.ToolkitTestkitPlugin"
        }
        create("toolkitVersioning") {
            id = "me.whereareiam.toolkit.versioning"
            implementationClass = "me.whereareiam.toolkit.versioning.ToolkitVersioningPlugin"
        }
    }
}
