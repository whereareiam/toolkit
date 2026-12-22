package me.whereareiam.toolkit.shipshape.rule.packages

import me.whereareiam.toolkit.architecture.type.ArchitectureKind
import me.whereareiam.toolkit.shipshape.verification.LayoutFixture
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path

class RoleLastRuleTest {
	@TempDir
	lateinit var directory: Path

	private val rule = RoleLastRule()

	@Test
	fun `a role folder stands last, alone, below its subject or below another role folder`() {
		val fixture = LayoutFixture.service(directory)
			.java("session-api", "main", "com.example.session.SessionService")
			.java("session-api", "main", "com.example.session.model.Session")
			.java("session-api", "main", "com.example.session.token.model.TokenPair")
			.java("session-api", "main", "com.example.session.token.type.TokenKind")
			.java("session-common", "main", "com.example.session.model.config.SessionSettings")

		assertThat(fixture.breaches(rule)).isEmpty()
	}

	@Test
	fun `a subject below a role folder is refused with the name it should have`() {
		val fixture = LayoutFixture.service(directory)
			.java("session-api", "main", "com.example.session.exception.token.TokenException")
			.java("session-api", "main", "com.example.session.model.token.TokenPair")
			.java("session-api", "main", "com.example.session.model.token.type.TokenKind")
			.java("session-common", "main", "com.example.session.model.config.token.TokenSettings")
			.java("session-common", "test", "com.example.session.type.token.TokenKindTest")

		assertThat(fixture.breaches(rule)).containsExactly(
			"role-last $API/exception/token puts the role exception before what the package is about; name it session.token.exception",
			"role-last $API/model/token puts the role model before what the package is about; name it session.token.model",
			"role-last $API/model/token/type puts the role model before what the package is about; name it session.token.type",
			"role-last session-common/src/main/java/com/example/session/model/config/token puts the role model before what the package " +
				"is about; name it session.token.model.config",
			"role-last session-common/src/test/java/com/example/session/type/token puts the role type before what the package is " +
				"about; name it session.token.type",
		)
	}

	@Test
	fun `a package that holds only Kotlin is held as well`() {
		val folder = "session-common/src/main/kotlin/com/example/session/model/token"
		val fixture = LayoutFixture.service(directory).file("$folder/TokenView.kt", "package com.example.session.model.token\n")

		assertThat(fixture.breaches(rule)).containsExactly(
			"role-last $folder puts the role model before what the package is about; name it session.token.model",
		)
	}

	@Test
	fun `a word is a subject in a module named after it and in a package root`() {
		val fixture = LayoutFixture(directory, "settings", packageRoots = setOf("com.example.type"))
			.module(":config:config-common", ArchitectureKind.IMPLEMENTATION)
			.java("config/config-common", "main", "com.example.config.reader.ConfigReader")
			.java("", "main", "com.example.type.settings.Settings")
			.java("config/config-common", "main", "com.example.config.model.reader.ReaderState")

		assertThat(fixture.breaches(rule)).containsExactly(
			"role-last config/config-common/src/main/java/com/example/config/model/reader puts the role model before what the package " +
				"is about; name it com.example.config.reader.model",
		)
	}

	private companion object {
		const val API = "session-api/src/main/java/com/example/session"
	}
}
