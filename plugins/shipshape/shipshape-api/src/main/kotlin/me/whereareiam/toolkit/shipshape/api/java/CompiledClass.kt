package me.whereareiam.toolkit.shipshape.api.java

import me.whereareiam.toolkit.linkage.ClassPath
import org.objectweb.asm.tree.AbstractInsnNode
import org.objectweb.asm.tree.ClassNode
import org.objectweb.asm.tree.LineNumberNode

/**
 * One class as the compiler wrote it from a Java file of the build, read with ASM: what annotation processors such as
 * Lombok generated is in it, and every call names the type it is made on. A nested, a local or an anonymous class is a
 * class of its own, compiled from the same file.
 */
class CompiledClass(
	/** The Java file the class was compiled from. */
	val source: JavaSource,
	/** The class file, read whole: its members, their instructions and the lines they were compiled from. */
	val node: ClassNode,
	/**
	 * What the class was compiled against, where a rule finds out what another type is: the classes of its own source
	 * set, then its source set's class path, then the JDK it was compiled with.
	 */
	val classPath: ClassPath,
) {
	/** The line of [source] that [instruction], one of [node]'s, was compiled from, counted from 1; 0 where the class keeps no lines. */
	fun lineOf(instruction: AbstractInsnNode): Int =
		generateSequence(instruction, AbstractInsnNode::getPrevious).filterIsInstance<LineNumberNode>().firstOrNull()?.line ?: 0
}
