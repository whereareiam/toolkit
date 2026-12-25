package me.whereareiam.toolkit.shipshape.rule.language.overriding

import me.whereareiam.toolkit.shipshape.annotation.OverrideFor
import me.whereareiam.toolkit.shipshape.verification.LayoutFixture
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path

class NeedlessOverrideRuleTest {
	@TempDir
	lateinit var directory: Path

	private val rule = NeedlessOverrideRule()

	@Test
	fun `an override that uses nothing its method is overridden for is a breach, in the first line of its body`() {
		val fixture = withControl().control("Button", """
			protected boolean pointer(PointerEvent event) {
				if (event.kind() != PointerEvent.Kind.PRESS) return false;

				return true;
			}
		""")

		assertThat(fixture.breaches(rule)).containsExactly(breach("Button", 7))
	}

	@Test
	fun `an override that asks for a member its method is overridden for is none, wherever the class asks`() {
		val fixture = withControl().control("Slider", """
			protected boolean pointer(PointerEvent event) {
				return moved(event);
			}

			private boolean moved(PointerEvent event) {
				return event.x() > 3;
			}
		""").control("Later", """
			protected boolean pointer(PointerEvent event) {
				Runnable run = () -> System.out.println(event.x());
				run.run();

				return true;
			}
		""").control("Grip", """
			protected boolean pointer(PointerEvent event) {
				return event.kind() == PointerEvent.Kind.DRAG;
			}
		""")

		assertThat(fixture.breaches(rule)).isEmpty()
	}

	@Test
	fun `a switch counts by the constants it names`() {
		val fixture = withControl().control("Held", """
			protected boolean pointer(PointerEvent event) {
				return switch (event.kind()) {
					case DRAG -> true;
					default -> false;
				};
			}
		""").control("Pressed", """
			protected boolean pointer(PointerEvent event) {
				return switch (event.kind()) {
					case PRESS -> true;
					default -> false;
				};
			}
		""")

		assertThat(fixture.breaches(rule)).containsExactly(breach("Pressed", 7))
	}

	@Test
	fun `an override that hands what it is given to another type is none, and one that hands it back is`() {
		val fixture = withControl().java(COMMON, "main", "com.example.menu.Widget", """
			import com.example.input.PointerEvent;

			public class Widget {
				boolean clicked(PointerEvent event) {
					return event.x() > 0;
				}
			}
		""".trimIndent()).control("Embedded", """
			private final Widget widget = new Widget();

			protected boolean pointer(PointerEvent event) {
				return widget.clicked(event);
			}
		""").control("Referred", """
			private final Widget widget = new Widget();

			protected boolean pointer(PointerEvent event) {
				java.util.function.Predicate<PointerEvent> clicked = widget::clicked;

				return clicked.test(event);
			}
		""").control("Inherited", """
			protected boolean pointer(PointerEvent event) {
				return above(event);
			}
		""").control("Passed", """
			protected boolean pointer(PointerEvent event) {
				return event.kind() == PointerEvent.Kind.PRESS || super.pointer(event);
			}
		""")

		assertThat(fixture.breaches(rule)).containsExactly(breach("Passed", 7))
	}

	@Test
	fun `the statement holds through the types between, and for an interface's method`() {
		val fixture = withControl().control("Button", """
			protected boolean pointer(PointerEvent event) {
				return event.x() > 0;
			}
		""").java(COMMON, "main", "com.example.menu.RedButton", """
			import com.example.input.PointerEvent;

			public class RedButton extends Button {
				@Override
				protected boolean pointer(PointerEvent event) {
					return true;
				}
			}
		""".trimIndent()).java(API, "main", "com.example.input.Listener", """
			import me.whereareiam.toolkit.shipshape.annotation.OverrideFor;

			public interface Listener {
				@OverrideFor(value = "x", instead = "leave it out")
				default void heard(PointerEvent event) {
				}
			}
		""".trimIndent()).java(COMMON, "main", "com.example.menu.Deaf", """
			import com.example.input.Listener;
			import com.example.input.PointerEvent;

			public class Deaf implements Listener {
				@Override
				public void heard(PointerEvent event) {
					System.out.println("heard");
				}
			}
		""".trimIndent())

		assertThat(fixture.breaches(rule)).containsExactlyInAnyOrder(
			breach("RedButton", 8),
			"needless-override session-common/src/main/java/com/example/menu/Deaf.java:9 overrides heard and uses none of what it is " +
				"overridden for (x); leave it out, or declare the class: overridesByHand(\"com.example.menu.Deaf\", why)",
		)
	}

	@Test
	fun `a method nothing is said of, one of another signature and one that is no override are left alone`() {
		val fixture = withControl().control("Plain", """
			protected boolean keyboard(PointerEvent event) {
				return true;
			}

			protected boolean pointer(int button) {
				return true;
			}

			static boolean pointer(String word) {
				return true;
			}
		""")

		assertThat(fixture.breaches(rule)).isEmpty()
	}

	@Test
	fun `a class declared with its reason is excused, and a declaration that excuses nothing is a breach`() {
		val fixture = withControl().control("Card", """
			protected boolean pointer(PointerEvent event) {
				return true;
			}
		""").excusing(
			NeedlessOverrideRule.OVERRIDES_BY_HAND,
			"com.example.menu.Card" to "A press on the card stays with it",
			"com.example.menu.Gone" to "It was",
		)

		assertThat(fixture.breaches(rule)).singleElement().asString().startsWith("unused-exemption").contains("com.example.menu.Gone")
	}

	/** A control whose `pointer` is overridden for the place of a press and a drag alone, in the API of the service. */
	private fun withControl(): LayoutFixture = LayoutFixture.service(directory).library(OverrideFor::class.java)
		.java(API, "main", "com.example.input.PointerEvent", """
			public record PointerEvent(Kind kind, double x) {
				public enum Kind {
					PRESS, DRAG
				}
			}
		""".trimIndent())
		.java(API, "main", "com.example.input.Control", """
			import me.whereareiam.toolkit.shipshape.annotation.OverrideFor;

			public abstract class Control {
				@OverrideFor(value = {"x", "DRAG"}, instead = "say what a press does in action()")
				protected boolean pointer(PointerEvent event) {
					return false;
				}

				protected boolean keyboard(PointerEvent event) {
					return false;
				}

				protected final boolean above(PointerEvent event) {
					return event.x() > 0;
				}
			}
		""".trimIndent())

	/** A control of the name [name] in the service's logic, its [members] beginning in the sixth line of the file. */
	private fun LayoutFixture.control(name: String, members: String): LayoutFixture = java(
		COMMON, "main", "com.example.menu.$name",
		"import com.example.input.*;\n\npublic class $name extends Control {\n${members.trimIndent().prependIndent("\t")}\n}\n",
	)

	private fun breach(name: String, line: Int): String =
		"needless-override session-common/src/main/java/com/example/menu/$name.java:$line overrides pointer and uses none of what " +
			"it is overridden for (x, DRAG); say what a press does in action(), or declare the class: " +
			"overridesByHand(\"com.example.menu.$name\", why)"

	private companion object {
		const val API = "session-api"
		const val COMMON = "session-common"
	}
}
