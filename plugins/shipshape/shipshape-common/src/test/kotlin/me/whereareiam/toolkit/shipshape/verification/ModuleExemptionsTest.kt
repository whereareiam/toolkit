package me.whereareiam.toolkit.shipshape.verification

import me.whereareiam.toolkit.shipshape.api.exemption.ExemptionDeclaration
import me.whereareiam.toolkit.shipshape.api.exemption.ExemptionKind
import me.whereareiam.toolkit.shipshape.api.exemption.ExemptionPlace
import me.whereareiam.toolkit.shipshape.api.report.Breach
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class ModuleExemptionsTest {
	@Test
	fun `a module excuses the places it declares, in its own folder and in the modules below it`() {
		val editor = ModuleExemptions("editor/build.gradle.kts", listOf(LAUNCH_DECLARED))

		assertThat(editor.excuses(breach("editor/src/main/java/Launch.java", LAUNCH))).isTrue()
		assertThat(editor.excuses(breach("editor/editor-launch/src/main/java/Launch.java", LAUNCH))).isTrue()
	}

	@Test
	fun `a module excuses no other place, and none outside its folder`() {
		val editor = ModuleExemptions("editor/build.gradle.kts", listOf(LAUNCH_DECLARED))

		assertThat(editor.excuses(breach("editor/src/main/java/Other.java", "com.example.Other"))).isFalse()
		assertThat(editor.excuses(breach("editor-api/src/main/java/Launch.java", LAUNCH))).isFalse()
		assertThat(editor.excuses(Breach("editor/src/main/java/Launch.java", 3, "catches Exception"))).isFalse()
	}

	private fun breach(path: String, type: String): Breach = Breach(path, 3, "catches Exception", ExemptionPlace(BOUNDARY, type))

	private companion object {
		val BOUNDARY = ExemptionKind("catchesEverything")
		const val LAUNCH = "com.example.Launch"
		val LAUNCH_DECLARED = ExemptionDeclaration(BOUNDARY, LAUNCH, "Whatever a launch threw is its outcome", "shipshape")
	}
}
