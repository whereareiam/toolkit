package me.whereareiam.toolkit.sources

import org.gradle.api.GradleException
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.file.SourceDirectorySet
import org.gradle.api.tasks.SourceSetContainer
import java.io.File

/**
 * Builds a project for the version its directory is named after, such as `server/1.21.11`, from the sources its
 * versions share.
 *
 * Every source set takes the Java sources and resources of `src/` beside the version directories, then those of each
 * version directory up to the project's own. A file more than one of them holds is taken from the newest, so a version
 * directory holds only what changed in its version.
 */
class ToolkitVersionSourcesPlugin : Plugin<Project> {
	override fun apply(project: Project) {
		val directory = project.projectDir
		val version = Version.of(directory)
		if (version == null) {
			// Only once the project is evaluated: Gradle also applies the plugins of a convention plugin to a project of its
			// own, which it never evaluates, to generate their accessors.
			project.afterEvaluate {
				throw GradleException("$project applies version-sources, but its directory is not named after a version")
			}
			return
		}

		val shared = directory.parentFile
		val older = shared.listFiles().orEmpty()
			.mapNotNull { file -> Version.of(file)?.takeIf { it < version }?.let { it to file } }
			.sortedBy { it.first }
			.map { it.second }
		val layers = (listOf(shared) + older + directory).map { it.resolve("src") }

		project.plugins.withId("java-base") {
			project.extensions.getByType(SourceSetContainer::class.java).configureEach {
				java.takeNewestOf(layers.map { it.resolve("$name/java") })
				resources.takeNewestOf(layers.map { it.resolve("$name/resources") })
			}
		}
	}
}

// Adds the directories, given from the oldest, without the files a newer one holds too. The last is the project's own,
// which Gradle adds itself.
private fun SourceDirectorySet.takeNewestOf(directories: List<File>) {
	srcDirs(directories.dropLast(1))
	exclude { element ->
		val holder = directories.indexOfFirst { element.file.startsWith(it) }
		!element.isDirectory && holder >= 0 &&
			directories.drop(holder + 1).any { it.resolve(element.path).isFile }
	}
}
