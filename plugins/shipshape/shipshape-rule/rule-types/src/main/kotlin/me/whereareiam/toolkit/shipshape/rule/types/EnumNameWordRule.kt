package me.whereareiam.toolkit.shipshape.rule.types

import me.whereareiam.toolkit.shipshape.api.ClassRule
import me.whereareiam.toolkit.shipshape.api.RuleContext
import me.whereareiam.toolkit.shipshape.api.java.CompiledClass
import me.whereareiam.toolkit.shipshape.api.report.Breach
import me.whereareiam.toolkit.shipshape.api.type.Enforcement
import me.whereareiam.toolkit.shipshape.api.type.RoleFolder
import org.objectweb.asm.Opcodes
import org.objectweb.asm.Type
import org.objectweb.asm.tree.MethodInsnNode
import org.objectweb.asm.tree.MethodNode
import org.objectweb.asm.tree.analysis.Analyzer
import org.objectweb.asm.tree.analysis.AnalyzerException
import org.objectweb.asm.tree.analysis.SourceInterpreter

/**
 * An enum knows its own word, so main code outside of `type/` does not make it from the name of a constant: no text
 * that `name()` of an enum returns is lower-cased, cut or replaced in. It reads the compiled class, where every call
 * names the type it is made on, so a `name()` of a record, of a Lombok value or of any other type is none, however its
 * receiver is written. Code that holds any enum, a value of `Enum<…>` or of a type variable bounded by it, calls
 * `name()` on `Enum` itself and knows of no enum to ask, so the name of such a value's constant may become its word, as
 * an enum may make its own word from its own constants' names.
 */
internal class EnumNameWordRule : ClassRule {
	override val id = "enum-name-word"
	override val category = TypeRules.CATEGORY

	override val enforcement = Enforcement.FAILS

	override fun check(compiled: CompiledClass, context: RuleContext): List<Breach> {
		val source = compiled.source
		if (!source.main || source.isBelow(RoleFolder.TYPE)) return emptyList()

		return compiled.node.methods.flatMap { namesMadeWords(compiled, it) }
			.filter { ofAnotherEnum(compiled, it) }
			.map { Breach(source.path, compiled.lineOf(it), "$MAKES; ${TypeRules.ENUM_KNOWS_ITS_WORD}") }
			.sortedBy(Breach::line)
	}

	/** Every call of a `name()` in [method] whose text is lower-cased, cut or replaced in, as `kind.name().toLowerCase()` does. */
	private fun namesMadeWords(compiled: CompiledClass, method: MethodNode): List<MethodInsnNode> {
		if (method.instructions.size() == 0) return emptyList()

		val frames = try {
			Analyzer(SourceInterpreter()).analyze(compiled.node.name, method)
		} catch (failure: AnalyzerException) {
			throw IllegalStateException("Could not follow the values of ${compiled.node.name}.${method.name}${method.desc}", failure)
		}

		return method.instructions.withIndex().flatMap { (index, instruction) ->
			val made = instruction as? MethodInsnNode
			val frame = frames[index]
			if (made == null || frame == null || !makesAWord(made)) return@flatMap emptyList()

			val receiver = frame.getStack(frame.stackSize - Type.getArgumentCount(made.desc) - 1)
			receiver.insns.filterIsInstance<MethodInsnNode>().filter(::callsName)
		}
	}

	/** Says whether [call], a `name()`, is made on an enum other than `Enum` itself and other than the one [compiled] is or lies in. */
	private fun ofAnotherEnum(compiled: CompiledClass, call: MethodInsnNode): Boolean {
		val reading = compiled.node.name
		if (call.owner == ENUM || call.owner == reading || reading.startsWith("${call.owner}$")) return false

		return compiled.classPath.header(call.owner)?.isEnum == true
	}

	/**
	 * Says whether [call] turns a text into a word, once it was the name of a constant: `toLowerCase`, `substring` or
	 * `replace` of a `String`.
	 */
	private fun makesAWord(call: MethodInsnNode): Boolean =
		call.opcode == Opcodes.INVOKEVIRTUAL && call.owner == STRING && call.name in WORD_MAKERS

	/** Says whether [call] is a call of `name()`, an instance method that returns a text and takes nothing. */
	private fun callsName(call: MethodInsnNode): Boolean =
		call.opcode == Opcodes.INVOKEVIRTUAL && call.name == NAME && call.desc == NAME_DESCRIPTOR

	private companion object {
		const val MAKES = "makes an enum's word from the name of its constant"

		const val ENUM = "java/lang/Enum"
		const val STRING = "java/lang/String"
		const val NAME = "name"
		const val NAME_DESCRIPTOR = "()Ljava/lang/String;"

		/** What a text is turned into a word with, once it was the name of a constant. */
		val WORD_MAKERS = setOf("toLowerCase", "substring", "replace")
	}
}
