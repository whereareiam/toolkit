package me.whereareiam.toolkit.shipshape.rule.language.overriding

import me.whereareiam.toolkit.shipshape.api.java.CompiledClass
import org.objectweb.asm.ClassReader
import org.objectweb.asm.Handle
import org.objectweb.asm.Opcodes
import org.objectweb.asm.Type
import org.objectweb.asm.tree.AbstractInsnNode
import org.objectweb.asm.tree.ClassNode
import org.objectweb.asm.tree.FieldInsnNode
import org.objectweb.asm.tree.InvokeDynamicInsnNode
import org.objectweb.asm.tree.MethodInsnNode
import org.objectweb.asm.tree.MethodNode

/**
 * What a class does with what a method it overrides is given. The whole class is read, not the override's body alone,
 * which may leave each case to a method of its own.
 */
internal class ParameterUse(private val compiled: CompiledClass, private val override: MethodNode) {
	/** The types of the override's parameters. */
	private val given: Set<String> = objectsOf(override.desc)

	/**
	 * Says whether the class uses one of the members of [purpose], or hands what it is given on to another type, which
	 * may use them. Handing it back to the method it overrides is no use of it.
	 */
	fun serves(purpose: OverridePurpose): Boolean = compiled.node.methods.any { method ->
		method.instructions.any { instruction -> uses(instruction).any(purpose.members::contains) || handsOn(instruction) }
	}

	/** The members of the given types that [instruction] uses. */
	private fun uses(instruction: AbstractInsnNode): Set<String> = when (instruction) {
		is MethodInsnNode -> if (isGiven(instruction.owner)) setOf(instruction.name) else emptySet()
		is FieldInsnNode -> if (isGiven(instruction.owner)) setOf(instruction.name) else casesOf(instruction)
		else -> emptySet()
	}

	/**
	 * The constants a `switch` names a case for, where [field] is the table the compiler looks them up in: it writes the
	 * table into a class of its own, whose initializer names each constant that has a case.
	 */
	private fun casesOf(field: FieldInsnNode): Set<String> {
		if (!field.name.startsWith(SWITCH_TABLE) || !compiled.classPath.contains(field.owner)) return emptySet()

		val tables = ClassNode().also { compiled.classPath.reader(field.owner).accept(it, ClassReader.SKIP_DEBUG) }

		return tables.methods.flatMap { it.instructions }
			.filterIsInstance<FieldInsnNode>()
			.filter { isGiven(it.owner) }
			.map(FieldInsnNode::name)
			.toSet()
	}

	/** Says whether [instruction] gives another type what the override is given, by a call or as a method it refers to. */
	private fun handsOn(instruction: AbstractInsnNode): Boolean = when (instruction) {
		is MethodInsnNode -> takesGiven(instruction.desc) && !isOwn(instruction.owner, instruction.name, instruction.desc) &&
			!isOverridden(instruction)
		is InvokeDynamicInsnNode -> instruction.bsmArgs.filterIsInstance<Handle>()
			.any { takesGiven(it.desc) && !isOwn(it.owner, it.name, it.desc) }
		else -> false
	}

	private fun takesGiven(descriptor: String): Boolean = objectsOf(descriptor).any(given::contains)

	/** Says whether the class declares the method itself; one it only inherits is another type's, though called on this one. */
	private fun isOwn(owner: String, name: String, descriptor: String): Boolean =
		owner == compiled.node.name && compiled.node.methods.any { it.name == name && it.desc == descriptor }

	/** Says whether [call] is `super.pointer(event)` for an override of `pointer`. */
	private fun isOverridden(call: MethodInsnNode): Boolean =
		call.opcode == Opcodes.INVOKESPECIAL && call.name == override.name && call.desc == override.desc

	private fun isGiven(type: String): Boolean = given.any { type == it || type.startsWith("$it$") }

	private companion object {
		/** What the compiler begins the name of the table of a `switch` over an enum with. */
		const val SWITCH_TABLE = "\$SwitchMap$"

		fun objectsOf(descriptor: String): Set<String> =
			Type.getArgumentTypes(descriptor).filter { it.sort == Type.OBJECT }.map(Type::getInternalName).toSet()
	}
}
