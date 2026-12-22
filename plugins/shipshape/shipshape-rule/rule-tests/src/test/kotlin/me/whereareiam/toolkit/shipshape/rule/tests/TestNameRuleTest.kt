package me.whereareiam.toolkit.shipshape.rule.tests

import me.whereareiam.toolkit.architecture.type.ArchitectureKind
import me.whereareiam.toolkit.shipshape.verification.LayoutFixture
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path

class TestNameRuleTest {
	@TempDir
	lateinit var directory: Path

	private val rule = TestNameRule()

	@Test
	fun `a test is named after a class of the same package in the same module`() {
		val fixture = LayoutFixture.service(directory)
			.java(COMMON, "main", "com.example.session.DefaultSessionService")
			.java(COMMON, "test", "com.example.session.DefaultSessionServiceTest", test("DefaultSessionServiceTest"))
			.java(COMMON, "test", "com.example.session.FakeSessionStore")
			.java("", "main", "com.example.session.SessionServiceApplication")
			.java("", "test", "com.example.session.SessionServiceApplicationTest", test("SessionServiceApplicationTest"))

		assertThat(fixture.breaches(rule)).isEmpty()
	}

	@Test
	fun `a test of a class of another package or module mirrors nothing`() {
		val fixture = LayoutFixture.service(directory)
			.java("session-api", "main", "com.example.session.model.Session")
			.java(COMMON, "main", "com.example.session.DefaultSessionService")
			.java(COMMON, "test", "com.example.session.SessionTest", test("SessionTest"))
			.java(COMMON, "test", "com.example.session.store.DefaultSessionServiceTest", test("DefaultSessionServiceTest"))

		assertThat(fixture.breaches(rule)).containsExactly(
			"test-name $COMMON/$TESTS/SessionTest.java is named after no class of com.example.session in :session-common",
			"test-name $COMMON/$TESTS/store/DefaultSessionServiceTest.java is named after no class of com.example.session.store in " +
				":session-common",
		)
	}

	@Test
	fun `a class that holds tests is named as a test`() {
		val fixture = LayoutFixture.service(directory)
			.java(COMMON, "test", "com.example.session.SessionScenarios", test("SessionScenarios"))

		assertThat(fixture.breaches(rule)).containsExactly(
			"test-name $COMMON/$TESTS/SessionScenarios.java holds tests and is not named <Class>Test or <Class>IntegrationTest",
		)
	}

	@Test
	fun `the tag integration and the name IntegrationTest go together`() {
		val fixture = LayoutFixture.service(directory)
			.java(COMMON, "main", "com.example.session.DefaultSessionService")
			.java(
				COMMON, "test", "com.example.session.DefaultSessionServiceIntegrationTest", tagged("DefaultSessionServiceIntegrationTest"),
			)
			.java(COMMON, "test", "com.example.session.DefaultSessionServiceTest", tagged("DefaultSessionServiceTest"))
			.java(GRPC, "main", "com.example.session.adapter.grpc.GrpcSessionService")
			.java(
				GRPC, "test", "com.example.session.adapter.grpc.GrpcSessionServiceIntegrationTest",
				test("GrpcSessionServiceIntegrationTest"),
			)

		assertThat(fixture.breaches(rule)).containsExactly(
			"test-name $COMMON/$TESTS/DefaultSessionServiceTest.java is tagged integration and is not named <Class>IntegrationTest",
			"test-name $GRPC/$TESTS/adapter/grpc/GrpcSessionServiceIntegrationTest.java is named <Class>IntegrationTest and does not " +
				"carry @Tag(\"integration\")",
		)
	}

	@Test
	fun `the plain test of a class named Integration needs no tag`() {
		val fixture = LayoutFixture.service(directory)
			.java(COMMON, "main", "com.example.session.AccountIntegration")
			.java(COMMON, "test", "com.example.session.AccountIntegrationTest", test("AccountIntegrationTest"))

		assertThat(fixture.breaches(rule)).isEmpty()
	}

	@Test
	fun `a suite of tests without main code names its tests after what they check, and keeps the tag of an integration test`() {
		val fixture = LayoutFixture.service(directory)
			.module(":session-tests", ArchitectureKind.IMPLEMENTATION)
			.java("session-tests", "test", "com.example.session.journey.LoginJourneySystemTest", test("LoginJourneySystemTest"))
			.java("session-tests", "test", "com.example.session.journey.LoginStoreIntegrationTest", test("LoginStoreIntegrationTest"))
			.java("session-tests", "test", "com.example.session.journey.LoginScenarios", test("LoginScenarios"))
			.java("session-tests", "scenarios", "com.example.session.journey.LoginScenario")

		assertThat(fixture.breaches(rule)).containsExactly(
			"test-name session-tests/$TESTS/journey/LoginScenarios.java holds tests and is not named <Class>Test or " +
				"<Class>IntegrationTest",
			"test-name session-tests/$TESTS/journey/LoginStoreIntegrationTest.java is named <Class>IntegrationTest and does not " +
				"carry @Tag(\"integration\")",
		)
	}

	@Test
	fun `a test may name a class of another source set of code, but not one of the tests' own`() {
		val fixture = LayoutFixture.service(directory)
			.java(COMMON, "main", "com.example.session.DefaultSessionService")
			.java(COMMON, "generator", "com.example.session.SessionCatalog")
			.java(COMMON, "test", "com.example.session.SessionCatalogTest", test("SessionCatalogTest"))
			.java(COMMON, "testFixtures", "com.example.session.SessionFixture")
			.java(COMMON, "test", "com.example.session.SessionFixtureTest", test("SessionFixtureTest"))

		assertThat(fixture.breaches(rule)).containsExactly(
			"test-name $COMMON/$TESTS/SessionFixtureTest.java is named after no class of com.example.session in :session-common",
		)
	}

	@Test
	fun `a test in Java may name a class written in Kotlin`() {
		val fixture = LayoutFixture.service(directory)
			.java(COMMON, "main", "com.example.session.DefaultSessionService")
			.file("$COMMON/src/main/kotlin/com/example/session/SessionView.kt", "package com.example.session\n\nclass SessionView\n")
			.java(COMMON, "test", "com.example.session.SessionViewTest", test("SessionViewTest"))
			.java(COMMON, "test", "com.example.session.SessionPanelTest", test("SessionPanelTest"))

		assertThat(fixture.breaches(rule)).containsExactly(
			"test-name $COMMON/$TESTS/SessionPanelTest.java is named after no class of com.example.session in :session-common",
		)
	}

	/** A class with one test. */
	private fun test(type: String): String = "import org.junit.jupiter.api.Test;\n\nclass $type {\n\t@Test\n\tvoid works() {\n\t}\n}\n"

	/** A class with one test, tagged as one that needs Docker. */
	private fun tagged(type: String): String =
		"import org.junit.jupiter.api.Tag;\n${test(type).replace("\n\nclass ", "\n\n@Tag(\"integration\")\nclass ")}"

	private companion object {
		const val COMMON = "session-common"
		const val GRPC = "session-adapter/adapter-grpc"
		const val TESTS = "src/test/java/com/example/session"
	}
}
