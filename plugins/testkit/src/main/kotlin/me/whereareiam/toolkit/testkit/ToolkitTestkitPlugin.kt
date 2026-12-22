package me.whereareiam.toolkit.testkit

import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.tasks.testing.Test

/**
 * Makes the builds a project's tests run with Gradle's TestKit see every edit the test made before them.
 *
 * Gradle keeps what it read of a build's files between builds and relies on the operating system's file events to
 * learn of changes. A test that edits a file and builds again at once can be faster than the event, and the build then
 * runs with the old file, such as from its configuration cache. TestKit turns file watching off on Windows only.
 *
 * Every [Test] task gets a TestKit directory of its own, which is the Gradle user home of the builds its tests run, and
 * whose `gradle.properties` turns file watching off. A test needs to configure nothing on its `GradleRunner`.
 */
class ToolkitTestkitPlugin : Plugin<Project> {
	override fun apply(project: Project) {
		project.tasks.withType(Test::class.java).configureEach {
			val directory = project.objects.newInstance(TestKitDirectory::class.java)
			directory.location.set(temporaryDir.resolve("testkit"))
			directory.properties.put("org.gradle.vfs.watch", "false")

			jvmArgumentProviders.add(directory)
			doFirst(WriteTestKitProperties(directory))
		}
	}
}
