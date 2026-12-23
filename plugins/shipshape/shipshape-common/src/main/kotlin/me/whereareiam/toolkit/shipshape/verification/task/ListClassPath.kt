package me.whereareiam.toolkit.shipshape.verification.task

import org.gradle.api.DefaultTask
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.Provider
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault
import java.io.File

/**
 * Lists what a source set of a module is compiled against, for the task of a category to read. That task belongs to the
 * root project, and where modules build in parallel, Gradle resolves a module's class path for the module's own tasks
 * alone.
 */
@DisableCachingByDefault(because = "The list names files of this machine")
abstract class ListClassPath : DefaultTask() {
	/** The path of every file on the class path, in its order; the task that reads the files tracks what they hold. */
	@get:Input
	abstract val classPath: ListProperty<String>

	/** The list, one path a line. */
	@get:OutputFile
	abstract val list: RegularFileProperty

	/** The files on the class path, in its order, once this task has listed them. */
	@get:Internal
	val files: Provider<List<File>>
		get() = list.map { it.asFile.readLines().map(::File) }

	@TaskAction
	fun write() {
		list.get().asFile.writeText(classPath.get().joinToString("") { "$it\n" })
	}
}
