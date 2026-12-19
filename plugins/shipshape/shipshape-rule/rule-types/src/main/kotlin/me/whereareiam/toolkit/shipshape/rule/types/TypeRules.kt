package me.whereareiam.toolkit.shipshape.rule.types

import me.whereareiam.toolkit.shipshape.api.RuleCategory
import me.whereareiam.toolkit.shipshape.api.ShipshapeExtension

/** The rules of typed values: no `Object`, no choice by text, no state as text, enums that know their word. */
object TypeRules {
	/** The category the rules lie in, which `verifyTypes` runs. */
	@JvmField
	val CATEGORY = RuleCategory("types", "Verifies that values have types: no Object, no choice by text and no state as text.")

	/** What the rules of an enum's word ask instead. */
	internal const val ENUM_KNOWS_ITS_WORD = "the enum knows its word, as a field or a method of its own"

	/** Registers the rules with [shipshape]. */
	fun registerWith(shipshape: ShipshapeExtension) {
		shipshape.shape(EnumWordRule())
		shipshape.compiled(EnumNameWordRule())
		shipshape.shape(ObjectTypeRule())
		shipshape.shape(StringChoiceRule())
		shipshape.shape(StringStateRule())
	}
}
