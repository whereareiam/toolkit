package me.whereareiam.toolkit.shipshape.api

import me.whereareiam.toolkit.shipshape.api.java.CompiledClass
import me.whereareiam.toolkit.shipshape.api.java.JavaSource
import me.whereareiam.toolkit.shipshape.api.report.Breach

/**
 * A rule that needs what only the compiler knows: the type a method is called on, the call a value comes from, what
 * Lombok generated. It reads one class at a time as the compiler wrote it, and its category's task runs it once the
 * source sets it reads are compiled. A module that Gradle's Java plugin does not compile has no classes to read.
 */
interface ClassRule : Rule {
	/** The source sets whose classes the rule reads, `main` unless it says otherwise; its category's task waits for them to compile. */
	val sourceSets: Set<String>
		get() = setOf(JavaSource.MAIN)

	/**
	 * Holds one class against the rule.
	 *
	 * @param compiled the class as the compiler wrote it, with the Java file it was compiled from
	 * @param context what the rule may know of the build beside the class
	 * @return one breach per place that breaks the rule, each with its file, its line and what is asked instead;
	 * empty when the rule holds
	 */
	fun check(compiled: CompiledClass, context: RuleContext): List<Breach>
}
