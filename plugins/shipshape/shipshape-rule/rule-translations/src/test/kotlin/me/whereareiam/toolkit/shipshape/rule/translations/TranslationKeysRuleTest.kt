package me.whereareiam.toolkit.shipshape.rule.translations

import me.whereareiam.toolkit.shipshape.verification.LayoutFixture
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path

class TranslationKeysRuleTest {
	@TempDir
	lateinit var directory: Path

	private val rule = TranslationKeysRule()

	@Test
	fun `a build that names no languages is held to nothing`() {
		val fixture = LayoutFixture.service(directory).file(ENGLISH, WORDS)

		assertThat(fixture.breaches(rule)).isEmpty()
	}

	@Test
	fun `translations with every key and the same arguments pass, in whatever order their language takes them`() {
		val fixture = service()
			.file(ENGLISH, WORDS)
			.file("$LANG/de_de.json", """{ "session.open": "Sitzung öffnen", "session.joined": "%2${'$'}s ist %1${'$'}s beigetreten" }""")
			.file("$LANG/ru_ru.json", """{ "session.open": "Открыть сессию", "session.joined": "%s присоединился к %s" }""")

		assertThat(fixture.breaches(rule)).isEmpty()
	}

	@Test
	fun `a translation that is missing, lacks a key, has one of its own or takes other arguments is refused`() {
		val fixture = service()
			.file(ENGLISH, WORDS)
			.file("$LANG/de_de.json", "{\n  \"session.joined\": \"%s ist beigetreten\",\n  \"session.close\": \"Schließen\"\n}\n")

		assertThat(fixture.breaches(rule)).containsExactly(
			"translation-keys $LANG/de_de.json lacks session.open of en_us.json; say it in de_de",
			"translation-keys $LANG/de_de.json:3 has session.close, which en_us.json does not; remove it or write it there first",
			"translation-keys $LANG/de_de.json:2 says session.joined with the arguments [1\$s], where en_us.json takes " +
				"[1\$s, 2\$s]; take the same",
			"translation-keys $LANG/ru_ru.json is missing: say every word of en_us.json in ru_ru beside it",
		)
	}

	@Test
	fun `a file that is no object of keys is refused, and a lang folder outside the resources is not read`() {
		val fixture = service()
			.file(ENGLISH, WORDS)
			.file("$LANG/de_de.json", "[]")
			.file("$LANG/ru_ru.json", "{ \"session.open\": ")
			.file("session-common/lang/en_us.json", WORDS)

		assertThat(fixture.breaches(rule)).containsExactly(
			"translation-keys $LANG/de_de.json is no JSON object of keys and their words; write one",
			"translation-keys $LANG/ru_ru.json is no JSON object of keys and their words; write one",
		)
	}

	private fun service(): LayoutFixture = LayoutFixture.service(directory, translations = listOf("en_us", "de_de", "ru_ru"))

	private companion object {
		const val LANG = "session-common/src/main/resources/assets/session/lang"
		const val ENGLISH = "$LANG/en_us.json"
		const val WORDS = """{ "session.open": "Open the session", "session.joined": "%s joined %s (100%%)" }"""
	}
}
