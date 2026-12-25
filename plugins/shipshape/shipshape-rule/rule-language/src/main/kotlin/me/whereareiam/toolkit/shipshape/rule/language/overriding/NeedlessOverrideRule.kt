package me.whereareiam.toolkit.shipshape.rule.language.overriding

import me.whereareiam.toolkit.shipshape.api.ClassRule
import me.whereareiam.toolkit.shipshape.api.RuleContext
import me.whereareiam.toolkit.shipshape.api.exemption.ExemptionKind
import me.whereareiam.toolkit.shipshape.api.exemption.ExemptionPlace
import me.whereareiam.toolkit.shipshape.api.java.CompiledClass
import me.whereareiam.toolkit.shipshape.api.report.Breach
import me.whereareiam.toolkit.shipshape.api.type.Enforcement
import me.whereareiam.toolkit.shipshape.rule.language.LanguageRules
import org.objectweb.asm.Opcodes
import org.objectweb.asm.tree.LineNumberNode
import org.objectweb.asm.tree.MethodNode

/**
 * A method whose declaring type states what it is overridden for, with
 * [me.whereareiam.toolkit.shipshape.annotation.OverrideFor], is overridden for that: main code that overrides it and
 * uses nothing it is for does by hand what the type has a simpler way for. The statement stands on the method itself, in
 * the build or in a library it is compiled against, so a library says it once for every build that uses it. An override
 * that has a reason all the same is declared in the root build file: `shipshape { overridesByHand(type, reason) }`.
 */
internal class NeedlessOverrideRule : ClassRule {
	override val id = "needless-override"
	override val category = LanguageRules.CATEGORY

	override val enforcement = Enforcement.FAILS

	override val exemptions = setOf(OVERRIDES_BY_HAND)

	override fun check(compiled: CompiledClass, context: RuleContext): List<Breach> {
		val supertypes by lazy { Supertypes.of(compiled) }

		return compiled.node.methods.filter(::overrides).mapNotNull { method ->
			val purpose = supertypes.purposeOf(method) ?: return@mapNotNull null
			if (ParameterUse(compiled, method).serves(purpose)) return@mapNotNull null

			breach(compiled, method, purpose)
		}
	}

	private fun breach(compiled: CompiledClass, method: MethodNode, purpose: OverridePurpose): Breach {
		val type = compiled.source.qualifiedName

		return Breach(
			compiled.source.path, method.instructions.filterIsInstance<LineNumberNode>().firstOrNull()?.line ?: 0,
			"overrides ${method.name} and uses none of what it is overridden for (${purpose.members.joinToString()}); " +
				"${purpose.instead}, or declare the class: ${OVERRIDES_BY_HAND.declaration(type)}",
			ExemptionPlace(OVERRIDES_BY_HAND, type),
		)
	}

	/** Says whether [method] may be an override somebody wrote: it has a body and belongs to an instance. */
	private fun overrides(method: MethodNode): Boolean = method.access and NO_OVERRIDE == 0 && !method.name.startsWith("<")

	internal companion object {
		/** A class that overrides a method for a reason its declaring type does not foresee, by its full name. */
		val OVERRIDES_BY_HAND = ExemptionKind("overridesByHand")

		private const val NO_OVERRIDE = Opcodes.ACC_STATIC or Opcodes.ACC_PRIVATE or Opcodes.ACC_ABSTRACT or Opcodes.ACC_SYNTHETIC
	}
}
