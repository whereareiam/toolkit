package me.whereareiam.toolkit.sources

import org.gradle.testfixtures.ProjectBuilder
import org.gradle.testkit.runner.GradleRunner
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path

class ToolkitVersionSourcesPluginTest {

	@TempDir
	lateinit var projectDir: Path

	@BeforeEach
	fun versions() {
		write(
			"settings.gradle.kts",
			"""
			listOf("1.21.4", "1.21.11", "26.1").forEach { version ->
				val name = "server-" + version.replace('.', '-')
				include(":${'$'}name")
				project(":${'$'}name").projectDir = file("server/${'$'}version")
			}
			""".trimIndent()
		)
		listOf("1.21.4", "1.21.11", "26.1").forEach { version(it) }
	}

	@Test
	fun `takes a file from the newest directory up to its own version`() {
		text("server", "shared")
		text("server/1.21.4", "of 1.21.4", "names.txt")
		text("server/26.1", "of 26.1", "names.txt")

		assertEquals(mapOf("text.txt" to "shared", "names.txt" to "of 1.21.4"), resources("1.21.4"))
		assertEquals(mapOf("text.txt" to "shared", "names.txt" to "of 1.21.4"), resources("1.21.11"))
		assertEquals(mapOf("text.txt" to "shared", "names.txt" to "of 26.1"), resources("26.1"))
	}

	@Test
	fun `replaces a shared file from the version that holds it on`() {
		text("server", "shared")
		text("server/1.21.11", "of 1.21.11")

		assertEquals(mapOf("text.txt" to "shared"), resources("1.21.4"))
		assertEquals(mapOf("text.txt" to "of 1.21.11"), resources("26.1"))
	}

	@Test
	fun `compiles and tests one class of each name`() {
		write("server/src/main/java/Server.java", "class Server { String name() { return Names.NAME; } }")
		write("server/1.21.4/src/main/java/Names.java", """class Names { static final String NAME = "old"; }""")
		write("server/26.1/src/main/java/Names.java", """class Names { static final String NAME = "new"; }""")
		write("server/src/test/java/ServerTest.java", "class ServerTest { String name = new Server().name() + Expected.NAME; }")
		write("server/1.21.4/src/test/java/Expected.java", """class Expected { static final String NAME = "old"; }""")
		write("server/1.21.11/src/test/java/Expected.java", """class Expected { static final String NAME = "newer"; }""")

		runner("testClasses", "sourcesJar", "--configuration-cache").build()
		val again = runner("testClasses", "sourcesJar", "--configuration-cache").build()

		assertTrue(again.output.contains("Reusing configuration cache"), again.output)
	}

	@Test
	fun `notices a file a newer directory gains`() {
		text("server", "shared")
		assertEquals(mapOf("text.txt" to "shared"), resources("26.1"))

		text("server/1.21.11", "of 1.21.11")

		assertEquals(mapOf("text.txt" to "of 1.21.11"), resources("26.1"))
	}

	@Test
	fun `fails in a directory that is not named after a version`() {
		write("settings.gradle.kts", """include(":server")""")
		write("server/build.gradle.kts", BUILD_FILE)

		val result = runner("help").buildAndFail()

		assertTrue(result.output.contains("its directory is not named after a version"), result.output)
	}

	@Test
	fun `applies to the project Gradle generates a convention plugin's accessors with`() {
		val accessors = ProjectBuilder.builder().withProjectDir(projectDir.resolve("accessors").toFile()).build()

		accessors.pluginManager.apply("java-library")
		accessors.pluginManager.apply(ToolkitVersionSourcesPlugin::class.java)

		assertTrue(accessors.plugins.hasPlugin(ToolkitVersionSourcesPlugin::class.java))
	}

	private fun version(version: String) = write("server/$version/build.gradle.kts", BUILD_FILE)

	private fun text(directory: String, content: String, name: String = "text.txt") =
		write("$directory/src/main/resources/$name", content)

	private fun resources(version: String): Map<String, String> {
		runner(":server-${version.replace('.', '-')}:processResources", "--configuration-cache").build()
		val output = projectDir.resolve("server/$version/build/resources/main").toFile()
		return output.walk().filter { it.isFile }.associate { it.name to it.readText() }
	}

	private fun write(relativePath: String, content: String) {
		val file = projectDir.resolve(relativePath)
		Files.createDirectories(file.parent)
		Files.writeString(file, content)
	}

	private fun runner(vararg arguments: String): GradleRunner = GradleRunner.create()
		.withProjectDir(projectDir.toFile())
		.withPluginClasspath()
		.withArguments(*arguments, "--stacktrace")

	private companion object {
		// A sources jar fails on a file it is given twice.
		val BUILD_FILE = """
			plugins {
				`java-library`
				id("me.whereareiam.toolkit.version-sources")
			}

			java { withSourcesJar() }
			tasks.named<Jar>("sourcesJar") { duplicatesStrategy = DuplicatesStrategy.FAIL }
		""".trimIndent()
	}
}
