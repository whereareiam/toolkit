package me.whereareiam.toolkit.shipshape.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * States what a method is overridden for, where the type that declares it has a simpler way for everything else. A class
 * that overrides the method and uses nothing it is overridden for does by hand what the simpler way does for it, and
 * shipshape refuses it in every build that applies the plugin ({@code needless-override}), the library's own among them.
 *
 * <pre>{@code
 * public abstract class Control {
 *     public Runnable action() {
 *         return null;
 *     }
 *
 *     @OverrideFor(value = {"x", "y", "DRAG"}, instead = "say what a press does in action()")
 *     protected boolean pointer(PointerEvent event) {
 *         return false;
 *     }
 * }
 * }</pre>
 *
 * <p>It is kept in the class file, where shipshape reads it, and is not there at run time.</p>
 */
@Documented
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.CLASS)
public @interface OverrideFor {
	/**
	 * What an override has to use one of: the names of methods and constants of the types of the method's parameters, or
	 * of types nested in those.
	 *
	 * @return the names, such as {@code x} for {@code PointerEvent.x()} and {@code DRAG} for {@code PointerEvent.Kind.DRAG}
	 */
	String[] value();

	/**
	 * What to do instead of an override that uses none of them, as the reader of a breach is told it.
	 *
	 * @return an order without a full stop, such as {@code say what a press does in action()}
	 */
	String instead();
}
