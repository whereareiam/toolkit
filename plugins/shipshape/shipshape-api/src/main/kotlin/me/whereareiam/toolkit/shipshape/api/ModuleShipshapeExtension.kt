package me.whereareiam.toolkit.shipshape.api

import me.whereareiam.toolkit.shipshape.api.exemption.ExemptionKind
import org.gradle.api.GradleException
import org.gradle.api.provider.SetProperty

/**
 * The `shipshape` block of a module's build file: what the build says of the places below the module's folder alone, the
 * role folders they have and those it excuses from a rule, each with its reason. A build that leaves the module out so
 * leaves out what it declares as well. Everything else is said of the whole build, in the root build file's
 * [ShipshapeExtension].
 *
 * ```kotlin
 * shipshape {
 * 	exempt(LanguageRules.CATCHES_EVERYTHING, "com.example.delivery.DeliveryWorker", "A delivery that fails must not end the worker")
 * }
 * ```
 */
interface ModuleShipshapeExtension {
	/**
	 * The names of role folders the module and every module below its folder have beside the build's own
	 * ([ShipshapeExtension.roleFolders]): folders that carry the same name in each of these modules, so they are made for
	 * a single file as well (`lone-package`). For modules that repeat one layout, of which each holds only some files.
	 */
	val roleFolders: SetProperty<String>

	/**
	 * Excuses [place], which lies in the module or a module below its folder, from the rules that read [kind]. One that
	 * excuses nothing there fails the build (`unused-exemption`).
	 *
	 * @param place the place as the kind names it: a class by its full name, a module by its Gradle path
	 * @param reason why the rule does not hold there; it is what a reader of the build file is told
	 * @throws GradleException when the kind is not registered, the place or the reason is blank, or the module declares
	 * the place twice
	 */
	fun exempt(kind: ExemptionKind, place: String, reason: String)
}
