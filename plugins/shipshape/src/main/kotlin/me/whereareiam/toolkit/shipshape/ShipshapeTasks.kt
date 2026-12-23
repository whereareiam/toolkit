package me.whereareiam.toolkit.shipshape

import me.whereareiam.toolkit.architecture.ArchitectureKinds
import me.whereareiam.toolkit.architecture.type.ArchitectureKind
import me.whereareiam.toolkit.shipshape.api.BuildRule
import me.whereareiam.toolkit.shipshape.api.ClassRule
import me.whereareiam.toolkit.shipshape.api.ModuleShipshapeExtension
import me.whereareiam.toolkit.shipshape.api.Rule
import me.whereareiam.toolkit.shipshape.api.RuleCategory
import me.whereareiam.toolkit.shipshape.api.ShapeRule
import me.whereareiam.toolkit.shipshape.api.SourceRule
import me.whereareiam.toolkit.shipshape.api.buildfile.BuildFile
import me.whereareiam.toolkit.shipshape.api.java.JavaModule
import me.whereareiam.toolkit.shipshape.api.java.JavaSources
import me.whereareiam.toolkit.shipshape.verification.DefaultShipshapeExtension
import me.whereareiam.toolkit.shipshape.verification.task.CompiledSourceSet
import me.whereareiam.toolkit.shipshape.verification.task.ListClassPath
import me.whereareiam.toolkit.shipshape.verification.task.ParsedSources
import me.whereareiam.toolkit.shipshape.verification.task.VerifyCategory
import org.gradle.api.Project
import org.gradle.api.file.FileCollection
import org.gradle.api.plugins.JavaBasePlugin
import org.gradle.api.provider.Provider
import org.gradle.api.tasks.SourceSet
import org.gradle.api.tasks.SourceSetContainer
import org.gradle.api.tasks.compile.JavaCompile
import org.gradle.language.base.plugins.LifecycleBasePlugin

/**
 * Registers a task on the root project for every category a rule lies in, `verifyImports` for `imports`, as the
 * category appears, and makes each a part of `check`. Every task reads the Java's shape from one parse of the build,
 * and a task whose category has class rules waits for the source sets they read to compile, and for each module to list
 * what its own were compiled against.
 */
internal class ShipshapeTasks(
	private val project: Project,
	private val extension: DefaultShipshapeExtension,
) {
	private val parsedSources: Provider<ParsedSources> =
		project.gradle.sharedServices.registerIfAbsent(ParsedSources.NAME, ParsedSources::class.java) {
			parameters.javaRelease.set(extension.javaRelease)
		}

	fun register() {
		project.allprojects.forEach(::registerClassPathLists)
		extension.registry.eachCategory(::register)
	}

	/** Registers a task on [module] for each of its source sets, which lists what the source set is compiled against. */
	private fun registerClassPathLists(module: Project) {
		module.plugins.withType(JavaBasePlugin::class.java) {
			module.extensions.getByType(SourceSetContainer::class.java).all {
				val sourceSet = this

				module.tasks.register(classPathTaskName(sourceSet), ListClassPath::class.java) {
					description = "Lists what the source set ${sourceSet.name} is compiled against, for the rules of the compiled classes."
					classPath.set(sourceSet.compileClasspath.elements.map { files -> files.map { it.asFile.absolutePath } })
					list.set(module.layout.buildDirectory.file("shipshape/${sourceSet.name}-class-path.txt"))
				}
			}
		}
	}

	private fun register(category: RuleCategory) {
		val task = project.tasks.register(category.taskName, VerifyCategory::class.java) {
			val rules = project.provider { extension.registry.rulesOf(category) }
			val kinds = rules.map { it.flatMap(Rule::exemptions).toSet() }

			group = LifecycleBasePlugin.VERIFICATION_GROUP
			description = category.description
			this.category.set(category)
			deferral.set(project.provider { extension.registry.deferralOf(category) })
			this.rules.set(rules)
			modules.set(project.provider(this@ShipshapeTasks::modules))
			packageRoots.set(extension.packageRoots)
			wiringAnnotations.set(extension.wiringAnnotations)
			roleFolders.set(project.provider(this@ShipshapeTasks::roleFolders))
			translations.set(extension.translations)
			conventionPlugins.set(extension.conventionPlugins)
			exemptions.set(kinds.map(extension.registry::declared))
			moduleExemptions.set(kinds.map(extension.registry::declaredByModules))
			buildFile.set(project.buildFile.relativeTo(project.rootDir).invariantSeparatorsPath)
			javaRelease.set(extension.javaRelease)
			parser.set(Runtime.version().feature())
			compiled.set(rules.map(this@ShipshapeTasks::compiled))
			sources.from(rules.map(this@ShipshapeTasks::sourceFiles))
			buildFiles.from(rules.map(this@ShipshapeTasks::buildFiles))
			parsedSources.set(this@ShipshapeTasks.parsedSources)
			usesService(this@ShipshapeTasks.parsedSources)
			directory.set(project.layout.projectDirectory)
			report.set(project.layout.buildDirectory.file("verify-${category.id}/report.txt"))
		}

		project.tasks.named(LifecycleBasePlugin.CHECK_TASK_NAME) {
			dependsOn(task)
		}
	}

	/** The Java files, where a rule reads the Java, and the files beside them its source rules name. */
	private fun sourceFiles(rules: List<Rule>): FileCollection {
		val readsJava = rules.any { it is ShapeRule || it is ClassRule || it is SourceRule }
		val java = if (readsJava) setOf("**/${JavaSources.PATTERN}") else emptySet()

		return read(java + rules.filterIsInstance<SourceRule>().flatMap(SourceRule::reads))
	}

	/**
	 * The source sets the class rules of [rules] read, of every module Gradle's Java plugin compiles, each with the folder
	 * its Java classes are written to, which makes the task wait for its compilation.
	 */
	private fun compiled(rules: List<Rule>): List<CompiledSourceSet> {
		val read = rules.filterIsInstance<ClassRule>().flatMap(ClassRule::sourceSets).toSet()
		if (read.isEmpty()) return emptyList()

		return project.allprojects.sortedBy(Project::getPath).flatMap { module ->
			val sourceSets = module.extensions.findByType(SourceSetContainer::class.java) ?: return@flatMap emptyList()

			sourceSets.filter { it.name in read }.sortedBy(SourceSet::getName).map { compiled(module, it) }
		}
	}

	/** [sourceSet] of [module] as its compiler writes it, with what the module lists of its class path. */
	private fun compiled(module: Project, sourceSet: SourceSet): CompiledSourceSet {
		val compiler = module.tasks.named(sourceSet.compileJavaTaskName, JavaCompile::class.java).flatMap(JavaCompile::getJavaCompiler)
		val compiledAgainst = module.tasks.named(classPathTaskName(sourceSet), ListClassPath::class.java).flatMap(ListClassPath::files)

		return project.objects.newInstance(CompiledSourceSet::class.java).apply {
			this.module.set(module.path)
			this.sourceSet.set(sourceSet.name)
			classes.from(sourceSet.java.classesDirectory)
			classPath.from(compiledAgainst)
			javaHome.set(compiler.map { it.metadata.installationPath })
			javaVersion.set(compiler.map { it.metadata.languageVersion.asInt() })
		}
	}

	/** The name of the task that lists the class path of [sourceSet]: `listClassPath`, or `listTestClassPath` for `test`. */
	private fun classPathTaskName(sourceSet: SourceSet): String = sourceSet.getTaskName("list", "classPath")

	/** Every build file of the build of the scripts its build rules read. */
	private fun buildFiles(rules: List<Rule>): FileCollection =
		read(rules.filterIsInstance<BuildRule>().flatMap(BuildRule::scripts).map { "**/${it.fileName}" }.toSet())

	/** Every project of the build, each with its architecture kind. */
	private fun modules(): Map<JavaModule, ArchitectureKind> = project.allprojects.sortedBy(Project::getPath).associate {
		JavaModule(it.path, it.projectDir.relativeTo(project.rootDir).invariantSeparatorsPath, it.name) to ArchitectureKinds.of(it)
	}

	/** The role folders of every project, by its path: the build's own and those a build file at or above its folder names. */
	private fun roleFolders(): Map<String, Set<String>> {
		val own = extension.roleFolders.get()
		val named = project.allprojects.mapNotNull { module ->
			module.extensions.findByType(ModuleShipshapeExtension::class.java)?.let { module.projectDir to it.roleFolders.get() }
		}

		return project.allprojects.sortedBy(Project::getPath).associate { module ->
			module.path to own + named.filter { (folder, _) -> module.projectDir.startsWith(folder) }.flatMap { (_, names) -> names }
		}
	}

	/** The files [patterns] name below the root project's folder, without what a build left behind; none for no pattern. */
	private fun read(patterns: Set<String>): FileCollection {
		if (patterns.isEmpty()) return project.files()

		return project.fileTree(project.layout.projectDirectory) {
			include(patterns)
			exclude(BuildFile.LEFT_BEHIND.map { "**/$it/**" })
		}
	}
}
