package me.whereareiam.toolkit.testkit

import org.gradle.api.Action
import org.gradle.api.Task

/**
 * Writes the Gradle properties of a [TestKitDirectory] before the tests start.
 */
internal class WriteTestKitProperties(private val directory: TestKitDirectory) : Action<Task> {
	override fun execute(task: Task) {
		val file = directory.location.file("gradle.properties").get().asFile
		file.parentFile.mkdirs()
		file.writeText(directory.properties.get().toSortedMap().entries.joinToString("") { (name, value) -> "$name=$value\n" })
	}
}
