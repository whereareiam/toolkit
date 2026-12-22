package me.whereareiam.toolkit.testkit

import org.gradle.testkit.runner.GradleRunner
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.io.path.writeText

class ToolkitTestkitPluginTest {
	@TempDir
	lateinit var directory: Path

	/** Toolkit applies the plugin to its own tests, so this test's builds run in the directory the plugin made. */
	@Test
	fun `a build a test runs does not rely on file events`() {
		write("settings.gradle.kts", "rootProject.name = \"nested\"")

		val output = GradleRunner.create().withProjectDir(directory.toFile()).withArguments("help", "--info").build().output

		assertTrue(output.contains("File system watching is inactive"), output)
	}

	@Test
	fun `every test task gets a TestKit directory of its own, also one registered later`() {
		write("settings.gradle.kts", "rootProject.name = \"consumer\"")
		write(
			"build.gradle.kts",
			"""
			plugins {
				`java`
				id("me.whereareiam.toolkit.testkit")
			}

			tasks.register<Test>("functionalTest")
			tasks.register("printDirectories") {
				val arguments = tasks.withType<Test>().associate { test ->
					test.name to test.jvmArgumentProviders.flatMap { it.asArguments() }
				}
				val root = projectDir.absolutePath
				doLast { arguments.forEach { (name, values) -> println("directory " + name + " " + values.single().replace(root, "")) } }
			}
			""".trimIndent()
		)

		val output = GradleRunner.create().withProjectDir(directory.toFile()).withPluginClasspath()
			.withArguments("printDirectories", "--configuration-cache", "--stacktrace").build().output
		val directories = output.lines().filter { it.startsWith("directory ") }.map { it.replace('\\', '/') }.sorted()

		assertEquals(
			listOf(
				"directory functionalTest -Dorg.gradle.testkit.dir=/build/tmp/functionalTest/testkit",
				"directory test -Dorg.gradle.testkit.dir=/build/tmp/test/testkit",
			),
			directories,
		)
	}

	private fun write(file: String, text: String) = directory.resolve(file).writeText(text)
}
