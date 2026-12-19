package me.whereareiam.toolkit.shipshape.rule.types

import me.whereareiam.toolkit.shipshape.verification.LayoutFixture
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path

class EnumNameWordRuleTest {
	@TempDir
	lateinit var directory: Path

	private val rule = EnumNameWordRule()

	@Test
	fun `the name of a record, of a value or of the class itself is no enum's, and an enum spells its own word as it will`() {
		val fixture = withKind().java(GRPC, "main", "com.example.session.adapter.grpc.Channel", """
			import java.util.Locale;

			enum Channel {
				PLAIN, SECURE;

				String word() {
					return name().toLowerCase(Locale.ROOT);
				}

				String pair(Channel other) {
					return other.name().toLowerCase(Locale.ROOT) + "-" + word();
				}
			}
		""".trimIndent()).java(GRPC, "main", "com.example.session.adapter.grpc.PlayerSearch", """
			import java.util.List;
			import java.util.Locale;

			public class PlayerSearch {
				record PlayerHit(String name, boolean online) {
				}

				static final class Seen {
					private final String name;

					Seen(String name) {
						this.name = name;
					}

					String name() {
						return name;
					}
				}

				List<PlayerHit> found(List<PlayerHit> hits, String held) {
					return hits.stream().filter(hit -> hit.name().toLowerCase(Locale.ROOT).contains(held)).toList();
				}

				String seen(Seen seen) {
					return seen.name().substring(1);
				}

				String name() {
					return name().replace('a', 'b');
				}
			}
		""".trimIndent())

		assertThat(fixture.breaches(rule)).isEmpty()
	}

	@Test
	fun `main code outside of type does not make an enum's word from the name of its constant, of its own or of the JDK`() {
		val fixture = withKind().java(GRPC, "main", "com.example.session.adapter.grpc.SessionMessageMapper", """
			import com.example.session.type.SessionKind;
			import java.util.Locale;
			import java.util.concurrent.TimeUnit;
			import java.util.function.Function;

			public class SessionMessageMapper {
				String word(SessionKind kind) {
					return kind.name().toLowerCase(Locale.ROOT);
				}

				Function<SessionKind, String> words() {
					return kind -> kind.name().replace('_', ' ');
				}

				String unit(TimeUnit unit) {
					return unit.name().substring(1);
				}

				String spelt(SessionKind kind) {
					return kind.word();
				}
			}
		""".trimIndent())

		assertThat(fixture.breaches(rule)).containsExactly(
			"enum-name-word $MAPPER:10 makes an enum's word from the name of its constant; $ASKED",
			"enum-name-word $MAPPER:14 makes an enum's word from the name of its constant; $ASKED",
			"enum-name-word $MAPPER:18 makes an enum's word from the name of its constant; $ASKED",
		)
	}

	@Test
	fun `code that holds any enum, not knowing which, makes its word from the constant's name`() {
		val fixture = withKind().java(GRPC, "main", "com.example.session.adapter.grpc.ForeignChoice", """
			import com.example.session.type.SessionKind;
			import java.util.Locale;
			import java.util.function.Function;

			public class ForeignChoice<E extends Enum<E>> {
				String id(Enum<?> value) {
					return value.name().toLowerCase(Locale.ROOT);
				}

				String word(E value) {
					return value.name().replace('_', ' ');
				}

				<T extends Enum<T>> String first(T value) {
					return value.name().substring(0, 1);
				}

				String kind(SessionKind value) {
					return value.name().toLowerCase(Locale.ROOT);
				}

				Function<SessionKind, String> words() {
					return value -> value.name().toLowerCase(Locale.ROOT);
				}
			}
		""".trimIndent())

		assertThat(fixture.breaches(rule)).containsExactly(
			"enum-name-word $FOREIGN:21 makes an enum's word from the name of its constant; $ASKED",
			"enum-name-word $FOREIGN:25 makes an enum's word from the name of its constant; $ASKED",
		)
	}

	@Test
	fun `a call is named at the line its name is written on, also where its chain began lines above`() {
		val fixture = withKind().java(GRPC, "main", "com.example.session.adapter.grpc.SessionMessageMapper", """
			import com.example.session.type.SessionKind;

			public class SessionMessageMapper {
				String word(SessionKind kind) {
					return kind
						.name()
						.substring(1);
				}
			}
		""".trimIndent())

		assertThat(fixture.breaches(rule)).containsExactly(
			"enum-name-word $MAPPER:8 makes an enum's word from the name of its constant; $ASKED",
		)
	}

	@Test
	fun `test code and an enum below type make a word of a name as they will`() {
		val fixture = withKind().java(GRPC, "test", "com.example.session.adapter.grpc.SessionWordTest", """
			import com.example.session.type.SessionKind;

			class SessionWordTest {
				String word() {
					return SessionKind.WEB.name().toLowerCase();
				}
			}
		""".trimIndent())

		assertThat(fixture.breaches(rule)).isEmpty()
	}

	/** `session-service` with `SessionKind` below the API's `type/`, an enum that spells its own word from its constants' names. */
	private fun withKind(): LayoutFixture = LayoutFixture.service(directory)
		.java("session-api", "main", "com.example.session.type.SessionKind", """
			import java.util.Locale;

			public enum SessionKind {
				WEB, PROGRAM {
					@Override
					public String word() {
						return name().substring(0, 4).toLowerCase(Locale.ROOT);
					}
				};

				public String word() {
					return name().toLowerCase(Locale.ROOT);
				}

				public String other(SessionKind kind) {
					return kind.name().toLowerCase(Locale.ROOT);
				}
			}
		""".trimIndent())

	private companion object {
		const val GRPC = "session-adapter/adapter-grpc"
		const val MAPPER = "$GRPC/src/main/java/com/example/session/adapter/grpc/SessionMessageMapper.java"
		const val FOREIGN = "$GRPC/src/main/java/com/example/session/adapter/grpc/ForeignChoice.java"
		const val ASKED = "the enum knows its word, as a field or a method of its own"
	}
}
