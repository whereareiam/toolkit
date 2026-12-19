package me.whereareiam.toolkit.shipshape.verification.task

import me.whereareiam.toolkit.linkage.ClassPath
import me.whereareiam.toolkit.linkage.JdkClasses
import me.whereareiam.toolkit.shipshape.api.java.CompiledClass
import me.whereareiam.toolkit.shipshape.api.java.JavaModule
import me.whereareiam.toolkit.shipshape.api.java.JavaSource
import me.whereareiam.toolkit.shipshape.api.java.JavaSources
import org.objectweb.asm.ClassReader
import org.objectweb.asm.tree.ClassNode
import java.io.File

/**
 * Reads the classes the Java compiler wrote for source sets of the build, each with the Java file it was compiled from,
 * and with what it was compiled against to find out what another type is. A class compiled from no Java file of its
 * source set, one of Kotlin or of a generated source, is not read.
 *
 * It opens the JDK of each Java home once, and closes them all on [close].
 */
class ClassFileReader(
	/** The Java files of the build, which each class is paired with. */
	private val sources: JavaSources,
) : AutoCloseable {
	private val jdks = linkedMapOf<File, JdkClasses>()

	/**
	 * Reads the classes of the source set [sourceSet] of [module].
	 *
	 * @param classes the folders the compiler wrote the source set's classes to
	 * @param classPath what the source set was compiled against
	 * @param javaHome the JDK it was compiled with
	 * @param each what to make of one class; it may keep nothing of the class, which is not readable after the call
	 * @return what [each] made of every class, in the order of their names
	 * @throws IllegalArgumentException when a class file cannot be read, as one newer than ASM reads
	 */
	fun <T> read(
		module: JavaModule,
		sourceSet: String,
		classes: Collection<File>,
		classPath: Collection<File>,
		javaHome: File,
		each: (CompiledClass) -> List<T>,
	): List<T> {
		val written = sources.of(module).filter { it.isOf(sourceSet) }.associateBy { it.packageName to it.file.name }
		if (written.isEmpty()) return emptyList()

		val jdk = jdks.getOrPut(javaHome.absoluteFile) { JdkClasses.open(javaHome.toPath()) }

		return ClassPath.open(classes.map(File::toPath), jdk).use { own ->
			ClassPath.open((classes + classPath).map(File::toPath), jdk).use { compiledAgainst ->
				own.classNames().sorted().flatMap { name ->
					val node = ClassNode().also { own.reader(name).accept(it, ClassReader.SKIP_FRAMES) }
					val source = sourceOf(node, written) ?: return@flatMap emptyList()

					each(CompiledClass(source, node, compiledAgainst))
				}
			}
		}
	}

	/** Closes every JDK it opened; the first failure is thrown with the others suppressed in it. */
	override fun close() {
		val opened = jdks.values.toList()
		jdks.clear()

		var failure: Exception? = null
		for (jdk in opened) {
			try {
				jdk.close()
			} catch (closing: Exception) {
				failure?.addSuppressed(closing) ?: run { failure = closing }
			}
		}
		failure?.let { throw it }
	}

	/** The Java file of [written], by its package and its file's name, that [node] was compiled from, or `null` when none was. */
	private fun sourceOf(node: ClassNode, written: Map<Pair<String, String>, JavaSource>): JavaSource? {
		val file = node.sourceFile ?: return null

		return written[node.name.substringBeforeLast('/', "").replace('/', '.') to file]
	}
}
