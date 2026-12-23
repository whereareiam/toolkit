package me.whereareiam.toolkit.shipshape

import me.whereareiam.toolkit.shipshape.api.ModuleShipshapeExtension
import me.whereareiam.toolkit.shipshape.api.ShipshapeExtension
import me.whereareiam.toolkit.shipshape.verification.DefaultModuleShipshapeExtension
import me.whereareiam.toolkit.shipshape.verification.DefaultShipshapeExtension
import org.gradle.api.GradleException
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.language.base.plugins.LifecycleBasePlugin
import javax.tools.ToolProvider

/**
 * Holds a build's Java and build files to the general rules of the standard: a task for each category of
 * rules, `verifyImports` and the others, each a part of `check`, over the root project and every module below it. Applied
 * to a module of such a build, it gives the module's build file a block for the role folders and the
 * exemptions of its own places.
 */
class ToolkitShipshapePlugin : Plugin<Project> {
	override fun apply(project: Project) {
		if (project == project.rootProject) applyToBuild(project) else applyToModule(project)
	}

	private fun applyToBuild(project: Project) {
		requireCompiler()
		project.pluginManager.apply(LifecycleBasePlugin::class.java)

		val extension = project.objects.newInstance(DefaultShipshapeExtension::class.java)
		project.extensions.add(ShipshapeExtension::class.java, ShipshapeExtension.NAME, extension)
		extension.packageRoots.convention(project.provider { setOf(project.group.toString()) - "" })
		BuiltInRules.registerWith(extension)
		ShipshapeTasks(project, extension).register()
	}

	/** Fails where Gradle runs on no JDK: the rules of a class's shape are written against its compiler and do not even load. */
	private fun requireCompiler() {
		if (ToolProvider.getSystemJavaCompiler() != null) return

		throw GradleException(
			"Shipshape cannot check the code: Gradle runs on a Java ${Runtime.version().feature()} runtime without the compiler, " +
				"which parses it. Run Gradle on a JDK.",
		)
	}

	private fun applyToModule(project: Project) {
		val build = project.rootProject.extensions.findByType(ShipshapeExtension::class.java) as? DefaultShipshapeExtension
			?: throw GradleException("$ID holds a build from its root project; apply it there, before ${project.path} declares exemptions")
		val buildFile = project.buildFile.relativeTo(project.rootDir).invariantSeparatorsPath

		val extension = project.objects.newInstance(DefaultModuleShipshapeExtension::class.java, build.registry, buildFile)
		project.extensions.add(ModuleShipshapeExtension::class.java, ShipshapeExtension.NAME, extension)
	}

	companion object {
		/** The id this plugin is applied by. */
		const val ID = "me.whereareiam.toolkit.shipshape"
	}
}
