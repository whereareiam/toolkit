package me.whereareiam.toolkit.shipshape.rule.packages

import me.whereareiam.toolkit.shipshape.api.RuleContext
import me.whereareiam.toolkit.shipshape.api.SourceRule
import me.whereareiam.toolkit.shipshape.api.java.JavaSource
import me.whereareiam.toolkit.shipshape.api.java.JavaSources
import me.whereareiam.toolkit.shipshape.api.report.Breach
import me.whereareiam.toolkit.shipshape.api.type.Enforcement

/**
 * No package is a long flat list, in main code and in tests. Once more than seven files lie directly in a package they
 * are grouped by what they are about, not by another role word: the files of `model` go to `token/model` and
 * `network/model`, because [RoleLastRule] keeps a role folder last. That holds for every package, the root of an api
 * with its contracts among them.
 *
 * A sealed type and the types of the package it permits count as one: Java keeps such a family in one package outside a
 * named module, so nothing could be grouped below it.
 */
internal class PackageSizeRule : SourceRule {
	override val id = "package-size"
	override val category = PackageRules.CATEGORY

	override val enforcement = Enforcement.FAILS

	override fun check(sources: JavaSources, context: RuleContext): List<Breach> = sources.all.groupBy(JavaSource::folder)
		.mapValues { (_, files) -> files.size - joined(files) }
		.filterValues { it > LIMIT }
		.map { (folder, held) ->
			Breach(
				folder, null,
				"holds $held files directly; a package holds at most $LIMIT, grouped by what they are about",
			)
		}

	/** How many of [files], those of one package, are no file of their own because a sealed type of the package permits them. */
	private fun joined(files: List<JavaSource>): Int {
		val names = files.map(JavaSource::typeName).toSet()

		return files.flatMap { permitted(it) - it.typeName }.toSet().count(names::contains)
	}

	/** The simple names of the types a sealed type of [source] permits; of a member type the name of the type it lies in. */
	private fun permitted(source: JavaSource): Set<String> = PERMITS.findAll(source.code)
		.flatMap { it.groupValues[1].split(',') }
		.map { it.trim().removePrefix("${source.packageName}.").substringBefore('.') }
		.toSet()

	private companion object {
		/** How many files a package holds directly. */
		const val LIMIT = 7

		/** What a sealed type permits: the names behind `permits`, up to the type's body. */
		val PERMITS = Regex("""\bpermits\s+([\w.\s,]+)\{""")
	}
}
