import org.gradle.api.plugins.JavaPluginExtension
import org.gradle.api.publish.PublishingExtension
import org.gradle.api.publish.maven.MavenPublication
import org.gradle.jvm.toolchain.JavaLanguageVersion

plugins {
    base
    id("me.whereareiam.toolkit.versioning")
}

// VERSION in CI; without it a development build of the next release worked out from git.
val projectVersion = toolkitVersioning.resolvedVersion().get()

allprojects {
    group = "me.whereareiam.toolkit"
    version = projectVersion

    repositories {
        gradlePluginPortal()
        mavenCentral()
    }
}

subprojects {
    plugins.withId("java-base") {
        extensions.configure<JavaPluginExtension> {
            toolchain {
                languageVersion.set(JavaLanguageVersion.of(21))
            }
        }
    }

    // The tests of a Gradle plugin run builds of their own.
    plugins.withId("java-gradle-plugin") {
        apply(plugin = "me.whereareiam.toolkit.testkit")
    }

    plugins.withId("maven-publish") {
        extensions.configure<PublishingExtension> {
            publications.withType<MavenPublication>().matching { it.name == "pluginMaven" }.configureEach {
                artifactId = artifactOf(project)
            }
            if (project.parent?.path == ":libraries") {
                publications.create<MavenPublication>("library") {
                    artifactId = project.name
                    from(components["java"])
                }
            }
            repositories {
                maven {
                    name = "whereAreIAm"
                    val visibility = providers.environmentVariable("PUBLISH_VISIBILITY")
                        .orElse("public")
                        .get()
                        .trim()
                        .lowercase()
                    val repositoryOverride = providers.environmentVariable("PUBLISH_MAVEN_REPOSITORY")
                        .orNull
                        ?.trim()
                        ?.takeIf(String::isNotBlank)
                    val repositoryKey = repositoryOverride ?: when (visibility) {
                        "public" -> "packages"
                        "private" -> "packages-private"
                        else -> error("PUBLISH_VISIBILITY must be public or private")
                    }
                    val baseUrl = providers.environmentVariable("PUBLISH_MAVEN_BASE_URL")
                        .orElse(providers.environmentVariable("MAVEN_REPOSITORY_BASE_URL"))
                        .orElse("https://registry.whereareiam.me/maven")
                        .get()
                        .trimEnd('/')
                    url = uri("$baseUrl/$repositoryKey")

                    credentials {
                        username = providers.environmentVariable("PUBLISH_USER")
                            .orElse(providers.gradleProperty("publishUser"))
                            .orNull
                            .orEmpty()
                        password = providers.environmentVariable("PUBLISH_TOKEN")
                            .orElse(providers.gradleProperty("publishToken"))
                            .orNull
                            .orEmpty()
                    }
                }
            }
        }
    }

    tasks.withType<Test>().configureEach {
        useJUnitPlatform()
    }
}

/**
 * The artifact of a module below `plugins/`, while a library below `libraries/` is published under its folder's name: a plugin is published under its folder's name, and a module inside a
 * plugin under its parent's artifact and its own name without the parent's role word, so `shipshape-rule/rule-flow`
 * publishes as `shipshape-rule-flow` and `shipshape/shipshape-api` as `shipshape-api`.
 */
fun artifactOf(module: Project): String {
    val parent = module.parent ?: return module.name
    if (parent.path == ":plugins") return module.name

    val role = parent.name.substringAfterLast('-')

    return artifactOf(parent) + "-" + module.name.removePrefix("$role-")
}
