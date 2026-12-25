package me.whereareiam.toolkit.shipshape.rule.language.overriding

import me.whereareiam.toolkit.shipshape.annotation.OverrideFor
import org.objectweb.asm.Type
import org.objectweb.asm.tree.AnnotationNode
import org.objectweb.asm.tree.MethodNode

/** What a type says one of its methods is overridden for, as [OverrideFor] states it. */
internal class OverridePurpose(
	/** The members of the parameters' types an override has to use one of. */
	val members: Set<String>,
	/** What to do instead of an override that uses none of them. */
	val instead: String,
) {
	companion object {
		private val ANNOTATION = Type.getDescriptor(OverrideFor::class.java)

		/** What [method], read from its class file, is said to be overridden for, or `null` when nothing is said of it. */
		fun of(method: MethodNode): OverridePurpose? {
			val stated = method.invisibleAnnotations.orEmpty().firstOrNull { it.desc == ANNOTATION } ?: return null
			val members = valueOf(stated, OverrideFor::value.name) as List<*>

			return OverridePurpose(members.map(Any?::toString).toSet(), valueOf(stated, OverrideFor::instead.name) as String)
		}

		/** The value the annotation [stated] gives [member]; a class file lists them as a name and its value in turn. */
		private fun valueOf(stated: AnnotationNode, member: String): Any = stated.values[stated.values.indexOf(member) + 1]
	}
}
