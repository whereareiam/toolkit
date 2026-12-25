package me.whereareiam.toolkit.shipshape.rule.language.overriding

import me.whereareiam.toolkit.shipshape.api.java.CompiledClass
import org.objectweb.asm.ClassReader
import org.objectweb.asm.tree.ClassNode
import org.objectweb.asm.tree.MethodNode

/**
 * The types a class extends and implements, itself and through others, the nearest first: those of its build and of the
 * libraries it is compiled against. A type of the JDK is none of them, as the JDK states no purpose of its methods.
 */
internal class Supertypes private constructor(private val types: List<ClassNode>) {
	/** What the nearest type that says so says [method] is overridden for, or `null` when none does or none declares it. */
	fun purposeOf(method: MethodNode): OverridePurpose? = types.firstNotNullOfOrNull { type ->
		type.methods.firstOrNull { it.name == method.name && it.desc == method.desc }?.let(OverridePurpose::of)
	}

	companion object {
		/** Reads the supertypes of [compiled] from what it was compiled against. */
		fun of(compiled: CompiledClass): Supertypes {
			val found = linkedMapOf<String, ClassNode>()
			var level = above(compiled.node)
			while (level.isNotEmpty()) {
				val read = level.filter { it !in found && compiled.classPath.contains(it) }.distinct().associateWith { name ->
					ClassNode().also { compiled.classPath.reader(name).accept(it, ClassReader.SKIP_CODE) }
				}
				found += read
				level = read.values.flatMap(::above)
			}

			return Supertypes(found.values.toList())
		}

		private fun above(type: ClassNode): List<String> = listOfNotNull(type.superName) + type.interfaces
	}
}
