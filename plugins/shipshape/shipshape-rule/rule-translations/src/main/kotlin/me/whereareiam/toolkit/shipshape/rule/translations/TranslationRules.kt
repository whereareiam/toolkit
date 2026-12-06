package me.whereareiam.toolkit.shipshape.rule.translations

import me.whereareiam.toolkit.shipshape.api.RuleCategory
import me.whereareiam.toolkit.shipshape.api.ShipshapeExtension

/**
 * The rules of translations: each language the build names says every word of the language its words are written in
 * first, with the same arguments. A build that names no languages (`shipshape { translations }`) is held to nothing.
 */
object TranslationRules {
	/** The category the rules lie in, which `verifyTranslations` runs. */
	@JvmField
	val CATEGORY = RuleCategory(
		"translations",
		"Verifies the translations the build names: each says every word of its source, with the same arguments.",
	)

	/** Registers the rules with [shipshape]. */
	fun registerWith(shipshape: ShipshapeExtension) {
		shipshape.source(TranslationKeysRule())
	}
}
