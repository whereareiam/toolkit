package me.whereareiam.toolkit.discovery

import org.gradle.api.GradleException
import org.gradle.api.Plugin
import org.gradle.api.initialization.Settings

/**
 * Discovers Gradle subprojects from directories containing a build script.
 *
 * A directory that holds its own settings script is a separate build and is left out together with everything below
 * it. Directories named in the `projectDiscovery` extension are left out as well. Projects are included once the
 * settings script has run, so the script decides what to exclude before any project exists.
 *
 * A project is named after its directory. A directory named after a version, such as `server/1.21.11`, is no valid
 * project name, so its project is named after the directory above it as well: `:server:server-1-21-11`.
 */
class ToolkitProjectDiscoveryPlugin : Plugin<Settings> {
	override fun apply(settings: Settings) {
		val discovery = settings.extensions.create("projectDiscovery", ProjectDiscoveryExtension::class.java)
		val root = settings.rootDir
		val paths = settings.providers.of(ProjectPaths::class.java) {
			parameters.rootDirectory.set(root)
		}

		settings.gradle.settingsEvaluated {
			val excluded = discovery.excludedDirectories.get()
			val discovered = paths.get()
			val unknown = excluded.filterNot { directory -> discovered.any { it.isWithin(directory) } }
			if (unknown.isNotEmpty())
				throw GradleException(
					"projectDiscovery excludes ${unknown.sorted().joinToString()}, which hold no discovered project"
				)

			discovered
				.filterNot { path -> excluded.any { path.isWithin(it) } }
				.forEach(settings::includeDirectory)
		}
	}
}

private val version = Regex("""\d+(\.\d+)+""")

private fun Settings.includeDirectory(path: String) {
	val directories = path.split('/')
	val names = directories.mapIndexed { index, directory ->
		if (!version.matches(directory)) return@mapIndexed directory
		val above = directories.getOrNull(index - 1) ?: rootProject.name
		"$above-$directory".replace('.', '-')
	}
	include(names.joinToString(":", prefix = ":"))
	if (names == directories) return

	// Gradle looks for a project in a directory of its name, and for the projects below it in there.
	directories.indices.forEach { index ->
		project(names.take(index + 1).joinToString(":", prefix = ":")).projectDir =
			rootDir.resolve(directories.take(index + 1).joinToString("/"))
	}
}

private fun String.isWithin(directory: String): Boolean = this == directory || startsWith("$directory/")
