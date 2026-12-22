package me.whereareiam.toolkit.shipshape.rule.tests

import me.whereareiam.toolkit.shipshape.api.RuleContext
import me.whereareiam.toolkit.shipshape.api.SourceRule
import me.whereareiam.toolkit.shipshape.api.java.JavaSource
import me.whereareiam.toolkit.shipshape.api.java.JavaSources
import me.whereareiam.toolkit.shipshape.api.report.Breach
import me.whereareiam.toolkit.shipshape.api.type.Enforcement

/**
 * A test class is named after a class of the same package in the same module, `<Class>Test` or
 * `<Class>IntegrationTest`, and the second name and the tag `integration` go together. A file of the source set
 * `test` that holds tests is read. The class may lie in any source set of the module that holds code rather than
 * tests: `main`, or another such as the `generator` a build runs to write data, but not `testFixtures` or a suite
 * of tests such as `dockerTest`, and it may be written in Kotlin, whose file then bears its name.
 *
 * A module without main code is a suite of tests across modules, such as the live suites of a build, whose tests are
 * named after the feature or behaviour they check: there is no class of the module to name them after, so only the
 * ending `Test` and the tag of an integration test are asked there. What such a suite keeps beside its tests, such as
 * the scenarios its tests run, does not make it a module of its own code.
 */
internal class TestNameRule : SourceRule {
	override val id = "test-name"
	override val category = TestRules.CATEGORY

	override val enforcement = Enforcement.FAILS

	override val reads = setOf("**/src/*/kotlin/**/*.kt")

	override fun check(sources: JavaSources, context: RuleContext): List<Breach> = sources.modules.flatMap { module ->
		val files = sources.of(module)
		val suite = files.none { it.isOf(JavaSource.MAIN) }

		files.filter { it.isOf(JavaSource.TEST) }.flatMap { misnamed(it, module.label, suite) }
	}

	/**
	 * What the file of a test, [source], breaks by its name and its tag.
	 *
	 * @param module how a breach names the module the file lies in
	 * @param suite whether the module is a suite of tests, without main code, whose tests name no class
	 */
	private fun misnamed(source: JavaSource, module: String, suite: Boolean): List<Breach> {
		val tagged = TAG.containsMatchIn(source.text)
		val named = source.typeName.endsWith(TEST)
		if (!named && !tagged && !TEST_METHOD.containsMatchIn(source.code)) return emptyList()

		val integration = source.typeName.endsWith(INTEGRATION_TEST)
		val covered = covered(source, named, integration)
		val name = when {
			!named -> "holds tests and is not named <Class>$TEST or <Class>$INTEGRATION_TEST"
			covered.isEmpty() && !suite -> "is named after no class of ${source.packageName.ifEmpty { "<none>" }} in $module"
			else -> null
		}

		return buildList {
			name?.let(::add)
			if (tagged && !integration) add("is tagged $INTEGRATION_TAG and is not named <Class>$INTEGRATION_TEST")
			// FooIntegrationTest may be the plain test of a class FooIntegration; then it needs no tag.
			if (integration && !tagged && source.typeName.removeSuffix(TEST) !in covered)
				add("is named <Class>$INTEGRATION_TEST and does not carry @Tag(\"$INTEGRATION_TAG\")")
		}.map { Breach(source.path, null, it) }
	}

	/** The classes of the package of [source] in its module's code, of any source set but tests, that the test's name names. */
	private fun covered(source: JavaSource, named: Boolean, integration: Boolean): List<String> = buildList {
		if (integration) add(source.typeName.removeSuffix(INTEGRATION_TEST))
		if (named) add(source.typeName.removeSuffix(TEST))
	}.filter(String::isNotEmpty).filter { name ->
		source.sourceSets.filterNot(::holdsTests).any { source.hasSibling(it, name) }
	}

	/** Says whether the source set [name] holds tests or what they share: `test`, `testFixtures`, `dockerTest`. */
	private fun holdsTests(name: String): Boolean = name.startsWith(JavaSource.TEST) || name.endsWith(TEST)

	private companion object {
		const val TEST = "Test"
		const val INTEGRATION_TEST = "IntegrationTest"

		/** The tag of a test that needs what runs outside its JVM. */
		const val INTEGRATION_TAG = "integration"

		val TAG = Regex("""@Tag\(\s*"$INTEGRATION_TAG"\s*\)""")
		val TEST_METHOD = Regex("""@(Test|ParameterizedTest|RepeatedTest|TestFactory|TestTemplate)(?!\w)""")
	}
}
