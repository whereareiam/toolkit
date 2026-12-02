package me.whereareiam.toolkit.linkage.type;

import org.jetbrains.annotations.NotNull;

/**
 * Why a reference does not link, each the error the JVM throws when it links the reference.
 */
public enum ProblemKind {
	/**
	 * The class does not exist: {@link NoClassDefFoundError}.
	 */
	MISSING_CLASS,

	/**
	 * The field or method exists neither in the class nor in its supertypes: {@link NoSuchFieldError} or
	 * {@link NoSuchMethodError}.
	 */
	MISSING_MEMBER,

	/**
	 * The class is an interface but is linked as a class: {@link IncompatibleClassChangeError}.
	 */
	CLASS_EXPECTED,

	/**
	 * The class is a class but is linked as an interface: {@link IncompatibleClassChangeError}.
	 */
	INTERFACE_EXPECTED,

	/**
	 * The member is not static but is linked as static: {@link IncompatibleClassChangeError}.
	 */
	STATIC_EXPECTED,

	/**
	 * The member is static but is linked through an instance: {@link IncompatibleClassChangeError}.
	 */
	INSTANCE_EXPECTED,

	/**
	 * The class or member is not accessible from the referencing class: {@link IllegalAccessError}.
	 */
	INACCESSIBLE;

	/**
	 * Says what is wrong with a subject.
	 *
	 * @param subject what the reference names, such as {@code class a.b.C} or {@code method a.b.C m()V}
	 * @return the description, such as {@code missing method a.b.C m()V}
	 */
	public @NotNull String describe(@NotNull String subject) {
		return switch (this) {
			case MISSING_CLASS, MISSING_MEMBER -> "missing " + subject;
			case CLASS_EXPECTED -> subject + " is an interface, linked as a class";
			case INTERFACE_EXPECTED -> subject + " is a class, linked as an interface";
			case STATIC_EXPECTED -> subject + " is not static, linked as static";
			case INSTANCE_EXPECTED -> subject + " is static, linked as instance";
			case INACCESSIBLE -> subject + " is not accessible";
		};
	}
}
