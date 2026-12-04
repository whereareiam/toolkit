package me.whereareiam.toolkit.versioning

import org.gradle.testkit.runner.GradleRunner
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path

class ToolkitVersioningPluginTest {

    @TempDir
    lateinit var projectDir: Path

    @Test
    fun `sets project version from VERSION environment variable`() {
        writeBuild(
            """
            plugins {
                id 'me.whereareiam.toolkit.versioning'
            }

            tasks.register('printVersioning') {
                doLast {
                    println("version=${'$'}{project.version}")
                    println("channel=${'$'}{toolkitVersioning.resolvedChannel().get()}")
                }
            }
            """.trimIndent()
        )

        val result = runner(mapOf("VERSION" to "1.2.3")).withArguments("printVersioning").build()

        assertTrue(result.output.contains("version=1.2.3"))
        assertTrue(result.output.contains("channel=release"))
    }

    @Test
    fun `without VERSION builds the next patch of the last release with the commits since`() {
        writePrintBuild()
        git("init", "-q")
        commit("first")
        git("tag", "v1.2.0")
        commit("second")
        commit("third")
        commit("fourth")

        val result = runner(emptyMap()).withArguments("printVersioning").build()

        assertTrue(result.output.contains("version=1.2.1-dev.3+${git("rev-parse", "--short=7", "HEAD")}"))
        assertTrue(result.output.contains("channel=development"))
    }

    @Test
    fun `without VERSION ignores development tags and finishes a pre-release`() {
        writePrintBuild()
        git("init", "-q")
        commit("first")
        git("tag", "v1.0.0")
        commit("second")
        git("tag", "v2.0.0-rc.1")
        git("tag", "2.1.0-dev.4+abcdef1")
        git("tag", "dev-abcdef1")
        commit("third")

        val result = runner(emptyMap()).withArguments("printVersioning").build()

        assertTrue(result.output.contains("version=2.0.0-dev.1+${git("rev-parse", "--short=7", "HEAD")}"))
    }

    @Test
    fun `without VERSION and without a release counts every commit towards the first release`() {
        writePrintBuild()
        git("init", "-q")
        commit("first")
        commit("second")

        val result = runner(emptyMap()).withArguments("printVersioning").build()

        assertTrue(result.output.contains("version=0.0.1-dev.2+${git("rev-parse", "--short=7", "HEAD")}"))
    }

    @Test
    fun `without VERSION and without git is a development build of the first release`() {
        writePrintBuild()

        val result = runner(emptyMap()).withArguments("printVersioning").build()

        assertTrue(result.output.contains("version=0.0.1-dev.0+unknown"))
        assertTrue(result.output.contains("channel=development"))
    }

    @Test
    fun `classifies semver prerelease versions as release`() {
        writeBuild(
            """
            plugins {
                id 'me.whereareiam.toolkit.versioning'
            }

            tasks.register('printVersioning') {
                doLast {
                    println("channel=${'$'}{toolkitVersioning.resolvedChannel().get()}")
                }
            }
            """.trimIndent()
        )

        val result = runner(mapOf("VERSION" to "v1.2.3-beta.2")).withArguments("printVersioning").build()

        assertTrue(result.output.contains("channel=release"))
    }

    @Test
    fun `classifies a development build of the next release as development`() {
        writeBuild(
            """
            plugins {
                id 'me.whereareiam.toolkit.versioning'
            }

            tasks.register('printVersioning') {
                doLast {
                    println("channel=${'$'}{toolkitVersioning.resolvedChannel().get()}")
                }
            }
            """.trimIndent()
        )

        val result = runner(mapOf("VERSION" to "0.4.1-dev.2+e2f8ced")).withArguments("printVersioning").build()

        assertTrue(result.output.contains("channel=development"))
    }

    @Test
    fun `respects custom environment variable default version and channel override`() {
        writeBuild(
            """
            plugins {
                id 'me.whereareiam.toolkit.versioning'
            }

            toolkitVersioning {
                channelOverride.set('release')
                defaultVersion.set('fallback')
                environmentVariableName.set('CUSTOM_VERSION')
            }

            tasks.register('printVersioning') {
                doLast {
                    println("version=${'$'}{project.version}")
                    println("channel=${'$'}{toolkitVersioning.resolvedChannel().get()}")
                }
            }
            """.trimIndent()
        )

        val fallbackResult = runner(emptyMap()).withArguments("printVersioning").build()
        val customEnvResult = runner(mapOf("CUSTOM_VERSION" to "branch-abcdef1")).withArguments("printVersioning").build()

        assertTrue(fallbackResult.output.contains("version=fallback"))
        assertTrue(fallbackResult.output.contains("channel=release"))
        assertTrue(customEnvResult.output.contains("version=branch-abcdef1"))
        assertTrue(customEnvResult.output.contains("channel=release"))
    }

    // Only PATH of the machine's environment, so git is found and a VERSION the machine sets does not leak in.
    private fun runner(environment: Map<String, String>): GradleRunner =
        GradleRunner.create()
            .withProjectDir(projectDir.toFile())
            .withPluginClasspath()
            .withEnvironment(mapOf("PATH" to System.getenv("PATH")) + environment)
            .forwardOutput()

    private fun writeBuild(buildScript: String) {
        Files.writeString(projectDir.resolve("settings.gradle"), "rootProject.name = 'test-project'\n")
        Files.writeString(projectDir.resolve("build.gradle"), buildScript)
    }

    private fun writePrintBuild() = writeBuild(
        """
        plugins {
            id 'me.whereareiam.toolkit.versioning'
        }

        tasks.register('printVersioning') {
            doLast {
                println("version=${'$'}{project.version}")
                println("channel=${'$'}{toolkitVersioning.resolvedChannel().get()}")
            }
        }
        """.trimIndent()
    )

    private fun commit(message: String) {
        Files.writeString(projectDir.resolve("change.txt"), message)
        git("add", "-A")
        git("-c", "user.name=Test", "-c", "user.email=test@example.org", "-c", "commit.gpgsign=false", "commit", "-q", "-m", message)
    }

    private fun git(vararg arguments: String): String {
        val process = ProcessBuilder(listOf("git", *arguments)).directory(projectDir.toFile()).redirectErrorStream(true).start()
        val output = process.inputStream.bufferedReader().readText().trim()
        check(process.waitFor() == 0) { "git ${arguments.joinToString(" ")} failed: $output" }
        return output
    }
}
