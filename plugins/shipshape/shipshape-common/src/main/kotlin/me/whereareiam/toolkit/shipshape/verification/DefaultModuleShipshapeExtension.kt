package me.whereareiam.toolkit.shipshape.verification

import me.whereareiam.toolkit.shipshape.api.ModuleShipshapeExtension
import me.whereareiam.toolkit.shipshape.api.ShipshapeExtension
import me.whereareiam.toolkit.shipshape.api.exemption.ExemptionKind
import javax.inject.Inject

/**
 * The `shipshape` block of the module whose build file is [buildFile]: it hands what the module declares to the build's
 * [registry], which the root project's tasks read.
 */
abstract class DefaultModuleShipshapeExtension @Inject constructor(
	private val registry: RuleRegistry,
	private val buildFile: String,
) : ModuleShipshapeExtension {
	override fun exempt(kind: ExemptionKind, place: String, reason: String) =
		registry.declareIn(buildFile, kind, place, reason, ShipshapeExtension.NAME)
}
