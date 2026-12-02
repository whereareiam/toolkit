package me.whereareiam.toolkit.linkage.type;

/**
 * What the instruction behind a reference requires of what it names, beyond its existence and access. Each unmet
 * requirement is an {@link IncompatibleClassChangeError} when the JVM links the reference.
 */
public enum Requirement {
	/**
	 * The member is static: {@code getstatic}, {@code putstatic} and {@code invokestatic} link it.
	 */
	STATIC,

	/**
	 * The member is not static: field access and invocations through an instance link it.
	 */
	INSTANCE,

	/**
	 * The owner is a class: a superclass, an instantiated class, or the owner of a class method reference.
	 */
	CLASS,

	/**
	 * The owner is an interface: an implemented interface or the owner of an interface method reference.
	 */
	INTERFACE
}
