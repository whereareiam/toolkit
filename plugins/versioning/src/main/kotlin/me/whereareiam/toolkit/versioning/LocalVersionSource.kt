package me.whereareiam.toolkit.versioning

import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.Property
import org.gradle.api.provider.ValueSource
import org.gradle.api.provider.ValueSourceParameters
import org.gradle.process.ExecOperations
import java.io.ByteArrayOutputStream
import java.io.File
import javax.inject.Inject

/**
 * The version of a build made without `VERSION`, in the form devops' `release/version/resolve` gives a development build
 * in CI, worked out from git instead of from GitHub: `<next release>-dev.<commits since the last release>+<commit>`,
 * such as `1.2.1-dev.3+a92e014`. The last release is the highest tag reachable from `HEAD` that the release pattern
 * accepts; the next one raises its patch, or is the release itself when the tag is a pre-release such as `2.0.0-rc.1`.
 * Without a release it is `0.0.1`; without git it is `0.0.1-dev.0+unknown`.
 */
abstract class LocalVersionSource : ValueSource<String, LocalVersionSource.Parameters> {
    interface Parameters : ValueSourceParameters {
        /** The repository's working tree, usually the root project's directory. */
        val directory: DirectoryProperty

        /** The pattern a release's tag matches, the extension's `releasePattern`. */
        val releasePattern: Property<String>
    }

    @get:Inject
    abstract val exec: ExecOperations

    override fun obtain(): String {
        val directory = parameters.directory.get().asFile
        val commit = git(directory, "rev-parse", "--short=7", "HEAD") ?: return "$FIRST_RELEASE-dev.0+unknown"

        val pattern = Regex(parameters.releasePattern.get())
        val release = git(directory, "tag", "--merged", "HEAD").orEmpty().lines()
            .map(String::trim)
            .filter { it.isNotEmpty() && pattern.matches(it) }
            .mapNotNull(Release::parse)
            .maxOrNull()
        val range = release?.let { "${it.tag}..HEAD" } ?: "HEAD"
        val commits = git(directory, "rev-list", "--count", range) ?: "0"

        return "${release?.next() ?: FIRST_RELEASE}-dev.$commits+$commit"
    }

    // Null when git is missing or the directory is no repository.
    private fun git(directory: File, vararg arguments: String): String? = try {
        val output = ByteArrayOutputStream()
        val result = exec.exec {
            workingDir = directory
            commandLine("git", *arguments)
            standardOutput = output
            errorOutput = ByteArrayOutputStream()
            isIgnoreExitValue = true
        }
        if (result.exitValue == 0) output.toString().trim() else null
    } catch (exception: Exception) {
        null
    }

    private data class Release(val tag: String, val major: Int, val minor: Int, val patch: Int, val preRelease: Boolean) :
        Comparable<Release> {

        fun next(): String = if (preRelease) "$major.$minor.$patch" else "$major.$minor.${patch + 1}"

        // A release orders above its own pre-releases.
        override fun compareTo(other: Release): Int =
            compareValuesBy(this, other, { it.major }, { it.minor }, { it.patch }, { if (it.preRelease) 0 else 1 })

        companion object {
            private val CORE = Regex("^v?(\\d+)\\.(\\d+)\\.(\\d+)(-[^+]*)?(\\+.*)?$")

            fun parse(tag: String): Release? = CORE.matchEntire(tag)?.let {
                val (major, minor, patch, preRelease) = it.destructured
                Release(tag, major.toInt(), minor.toInt(), patch.toInt(), preRelease.isNotEmpty())
            }
        }
    }

    companion object {
        /** The next release of a repository that has none yet. */
        const val FIRST_RELEASE = "0.0.1"
    }
}
