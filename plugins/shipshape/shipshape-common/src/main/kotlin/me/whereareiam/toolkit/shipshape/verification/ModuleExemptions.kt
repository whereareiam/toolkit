package me.whereareiam.toolkit.shipshape.verification

import me.whereareiam.toolkit.shipshape.api.Rule
import me.whereareiam.toolkit.shipshape.api.exemption.DeclaredExemptions
import me.whereareiam.toolkit.shipshape.api.exemption.ExemptionDeclaration
import me.whereareiam.toolkit.shipshape.api.exemption.ExemptionKind
import me.whereareiam.toolkit.shipshape.api.report.Breach
import me.whereareiam.toolkit.shipshape.api.report.Finding
import java.io.Serializable

/** What the build file of one module excuses below the module's folder. */
data class ModuleExemptions(
	/** The module's build file, by its path from the root project's folder. */
	val buildFile: String,
	val declarations: List<ExemptionDeclaration>,
) : Serializable {
	/** Tells whether [breach] lies below the module's folder, at a place the module declares. */
	fun excuses(breach: Breach): Boolean =
		breach.path.startsWith(buildFile.substringBeforeLast('/') + "/") && declarations.any { it.exemption == breach.exemption }

	/** A breach of each declaration that excuses nothing of [excused], the breaches this module [excuses]. */
	fun unused(excused: List<Pair<Rule, Breach>>, kinds: Set<ExemptionKind>): List<Finding> =
		DeclaredExemptions(declarations, buildFile).excuse(excused, kinds)

	private companion object {
		private const val serialVersionUID = 1L
	}
}
