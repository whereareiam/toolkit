package me.whereareiam.toolkit.testkit

import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.MapProperty
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.Internal
import org.gradle.process.CommandLineArgumentProvider

/**
 * The TestKit directory of one test task, handed to its test JVM. What its Gradle properties say is an input of the
 * task and where it lies is not, so test results stay relocatable in the build cache.
 */
abstract class TestKitDirectory : CommandLineArgumentProvider {
	/**
	 * Where the directory lies.
	 */
	@get:Internal
	abstract val location: DirectoryProperty

	/**
	 * The Gradle properties of every build that runs in the directory.
	 */
	@get:Input
	abstract val properties: MapProperty<String, String>

	override fun asArguments(): Iterable<String> = listOf("-Dorg.gradle.testkit.dir=${location.get().asFile.absolutePath}")
}
