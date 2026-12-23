package me.whereareiam.toolkit.shipshape.verification.task

import com.sun.source.tree.MethodTree
import me.whereareiam.toolkit.shipshape.api.java.JavaModule
import me.whereareiam.toolkit.shipshape.api.java.JavaSource
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.gradle.api.GradleException
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.io.path.createParentDirectories
import kotlin.io.path.writeText

class JdkParserTest {
	@TempDir
	lateinit var directory: Path

	@Test
	fun `the JDK that runs the tests reads its own language level and every older one`() {
		val whole = listOf(whole())

		listOf(null, RUNNING, 17).forEach { release -> assertThat(JdkParser(release).parse(whole)).hasSize(1) }
	}

	@Test
	fun `a JDK older than the sources is refused, and the one to run Gradle on is named`() {
		assertThatThrownBy { JdkParser(25, running = 21).parse(listOf(whole())) }
			.isInstanceOf(GradleException::class.java)
			.hasMessage("Gradle runs on Java 21, which cannot parse Java 25. Run Gradle on a JDK 25 or newer.")
	}

	@Test
	fun `a file is read as it is written, without what Lombok would add and with nothing resolved`() {
		val parsed = JdkParser(null).parse(listOf(source("Session", """
			package com.example.session.model;

			import lombok.Getter;
			import com.example.nowhere.Missing;

			@Getter
			public class Session {
				private final Missing owner;

				sealed interface Kind permits Web, Program {
				}

				String describe(Object value) {
					return switch (value) {
						case String text when !text.isEmpty() -> text;
						case null, default -> ${"\"\"\""}
							none
							${"\"\"\""};
					};
				}
			}
		"""))).single()

		assertThat(parsed.types.map { it.simpleName.toString() }).containsExactly("Session", "Kind")
		val methods = parsed.types.first().members.filterIsInstance<MethodTree>()

		assertThat(methods.map { "${it.name}:${parsed.lineOf(it)}" }).containsExactly("describe:13")
	}

	@Test
	fun `a file with a syntax error is refused with its place, and is never left out unread`() {
		val broken = source("Broken", "package com.example.session;\n\npublic class Broken {\n\tvoid open( {\n}\n")

		assertThatThrownBy { JdkParser(null).parse(listOf(broken, whole())) }
			.isInstanceOf(GradleException::class.java)
			.hasMessageContaining("does not understand every file:\n - src/main/java/Broken.java:4 ")
			.hasMessageNotContaining("Whole.java")
	}

	@Test
	fun `syntax newer than the level the sources are read at is refused with its place`() {
		val record = source("Session", "package com.example.session;\n\nrecord Session(int user) {\n}\n")

		assertThatThrownBy { JdkParser(11).parse(listOf(record)) }
			.isInstanceOf(GradleException::class.java)
			.hasMessageContaining("reading Java 11, does not understand every file:\n - src/main/java/Session.java:3 ")
	}

	@Test
	fun `nothing to read is nothing read, whatever runs Gradle`() {
		assertThat(JdkParser(null).parse(emptyList())).isEmpty()
		assertThat(JdkParser(25, running = 21).parse(emptyList())).isEmpty()
	}

	private fun whole(): JavaSource = source("Whole", "package com.example.session;\n\npublic class Whole {\n}\n")

	private fun source(type: String, text: String): JavaSource {
		val root = directory.resolve("src/main/java")
		val file = root.resolve("$type.java").createParentDirectories()
		file.writeText(text.trimIndent())

		return JavaSource(file.toFile(), root.toFile(), directory.toFile(), JavaModule(":", "", "session-service"))
	}

	private companion object {
		private val RUNNING = Runtime.version().feature()
	}
}
