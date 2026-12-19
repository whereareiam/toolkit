package me.whereareiam.toolkit.shipshape.verification.task

import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Classpath
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.Internal

/** One source set of a module as the Java compiler wrote it, which the class rules of a category read. */
abstract class CompiledSourceSet {
	/** The Gradle path of the module, `:session-common`. */
	@get:Input
	abstract val module: Property<String>

	/** The source set's name, `main` or `test`. */
	@get:Input
	abstract val sourceSet: Property<String>

	/** The folder the compiler wrote the source set's Java classes to, which is what makes the task wait for it. */
	@get:Classpath
	abstract val classes: ConfigurableFileCollection

	/** What the source set was compiled against. */
	@get:Classpath
	abstract val classPath: ConfigurableFileCollection

	/** The JDK the source set was compiled with; [javaVersion] is what tells a changed one. */
	@get:Internal
	abstract val javaHome: DirectoryProperty

	/** The language version of the JDK the source set was compiled with. */
	@get:Input
	abstract val javaVersion: Property<Int>
}
