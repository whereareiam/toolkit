package me.whereareiam.toolkit.shipshape.verification.task

import com.sun.source.util.JavacTask
import com.sun.source.util.Trees
import me.whereareiam.toolkit.shipshape.api.java.JavaSource
import me.whereareiam.toolkit.shipshape.api.java.ParsedSource
import org.gradle.api.GradleException
import java.io.File
import java.util.Locale
import javax.tools.Diagnostic
import javax.tools.DiagnosticCollector
import javax.tools.JavaFileObject
import javax.tools.ToolProvider

/**
 * Reads Java files with the parser of the JDK this build runs on (`javax.tools` and `com.sun.source`). It only parses:
 * no name is resolved, no annotation processor runs and nothing is compiled, so Lombok and the classpath of a module play
 * no part, and a rule sees the file as it is written.
 *
 * A library that parses Java was looked at and not taken: each follows a new language level by a release of its own,
 * and the JDK that compiles the code reads it already.
 */
class JdkParser(
	/** The language level the sources are written in, or `null` to read them at the level of the JDK that parses. */
	private val release: Int?,
	/** The Java release this build runs on. */
	private val running: Int = Runtime.version().feature(),
) {
	private val options: List<String> = listOf("-proc:none") + (release?.let { listOf("--release", it.toString()) } ?: emptyList())

	/**
	 * Parses [sources], all of them or none: a file left out would pass every rule unread.
	 *
	 * @return every file with its syntax tree, in the order of [sources]
	 * @throws GradleException when the Java that runs this build cannot parse them, because it is older than [release],
	 * or when a file has a syntax error; it says what to do about it
	 */
	fun parse(sources: List<JavaSource>): List<ParsedSource> {
		if (sources.isEmpty()) return emptyList()

		refuseOlderJdk()

		val compiler = ToolProvider.getSystemJavaCompiler()
		val diagnostics = DiagnosticCollector<JavaFileObject>()

		return compiler.getStandardFileManager(diagnostics, null, Charsets.UTF_8).use { manager ->
			val files = manager.getJavaFileObjectsFromFiles(sources.map(JavaSource::file))
			val task = compiler.getTask(null, manager, diagnostics, options, null, files) as JavacTask
			val units = task.parse().associateBy { written(it.sourceFile) }
			val positions = Trees.instance(task).sourcePositions
			refuseErrors(sources, diagnostics.diagnostics)

			sources.map { ParsedSource(it, units.getValue(it.file.absoluteFile), positions) }
		}
	}

	/** Fails where the Java that runs this build does not know the language level of the sources. */
	private fun refuseOlderJdk() {
		if (release == null || running >= release) return

		throw GradleException("Gradle runs on Java $running, which cannot parse Java $release. Run Gradle on a JDK $release or newer.")
	}

	/** Fails when [diagnostics] hold an error, naming the first of each file of [sources]. */
	private fun refuseErrors(sources: List<JavaSource>, diagnostics: List<Diagnostic<out JavaFileObject>>) {
		val errors = diagnostics.filter { it.kind == Diagnostic.Kind.ERROR }
		if (errors.isEmpty()) return

		val paths = sources.associate { it.file.absoluteFile to it.path }
		val places = errors.distinctBy { it.source?.let(::written) }.joinToString("\n") { error ->
			val place = error.source?.let { "${paths[written(it)]}:${error.lineNumber} " }.orEmpty()

			" - $place${error.getMessage(Locale.ENGLISH)}"
		}

		throw GradleException(
			"The parser of Java $running, reading Java ${release ?: running}, does not understand every file:\n$places\n" +
				"Correct the file, or, where it is written for a newer Java, set shipshape { javaRelease } to that release.",
		)
	}

	/** The file on disk that [parsed] was read from. */
	private fun written(parsed: JavaFileObject): File = File(parsed.toUri()).absoluteFile
}
