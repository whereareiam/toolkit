package me.whereareiam.toolkit.shipshape.rule.packages

import me.whereareiam.toolkit.shipshape.api.RuleContext
import me.whereareiam.toolkit.shipshape.api.SourceRule
import me.whereareiam.toolkit.shipshape.api.java.JavaModule
import me.whereareiam.toolkit.shipshape.api.java.JavaSources
import me.whereareiam.toolkit.shipshape.api.java.PackageFolder
import me.whereareiam.toolkit.shipshape.api.report.Breach
import me.whereareiam.toolkit.shipshape.api.type.Enforcement
import me.whereareiam.toolkit.shipshape.api.type.RoleFolder

/**
 * A package says what it is about before it says what kind of type it holds: `token.model`, not `model.token`. Everything
 * about one subject then lies together, and nothing but another role folder lies below `config`, `exception`, `model` or
 * `type`, as the shapes of configuration files do in `model.config`. That holds in every source set, in Java and in Kotlin.
 *
 * A word is no role folder where it is the subject itself: in a package root of the build, and in a module named after
 * it, as `config` is in `config-common`.
 */
internal class RoleLastRule : SourceRule {
	override val id = "role-last"
	override val category = PackageRules.CATEGORY

	override val enforcement = Enforcement.FAILS

	override val reads = setOf(JavaSources.KOTLIN)

	override fun check(sources: JavaSources, context: RuleContext): List<Breach> = sources.modules.flatMap { module ->
		val roles = ROLES - module.label.split(':', '-').toSet()

		sources.packagesOf(module).mapNotNull { breach(it, roles, context) }
	}

	/** What is wrong with the order of the words of [folder], or `null` when no subject lies below one of [roles]. */
	private fun breach(folder: PackageFolder, roles: Set<String>, context: RuleContext): Breach? {
		val words = folder.name.split('.').drop(context.rootOf(folder.name))
		val ordered = words.dropWhile { it !in roles }
		if (ordered.all(roles::contains)) return null

		val asked = words.takeWhile { it !in roles } + ordered.filterNot(roles::contains) + rolesOf(ordered, roles)

		return Breach(
			folder.path, null,
			"puts the role ${ordered.first()} before what the package is about; name it ${asked.joinToString(".")}",
		)
	}

	/** The role words the package keeps: those it ends in, else those it puts first. */
	private fun rolesOf(ordered: List<String>, roles: Set<String>): List<String> =
		ordered.takeLastWhile(roles::contains).ifEmpty { ordered.takeWhile(roles::contains) }

	/** How many words of the package [name] are those of a package root of the build. */
	private fun RuleContext.rootOf(name: String): Int = packageRoots.filter { "$name.".startsWith("$it.") }
		.maxOfOrNull { it.split('.').size } ?: 0

	private companion object {
		/** The role folders that stand last in a package. */
		val ROLES = setOf(RoleFolder.CONFIG, RoleFolder.EXCEPTION, RoleFolder.MODEL, RoleFolder.TYPE).map(RoleFolder::folder).toSet()
	}
}
