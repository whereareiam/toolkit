package me.whereareiam.toolkit.linkage.type;

/**
 * What a {@link me.whereareiam.toolkit.linkage.model.LinkageReference} names: a class, a field or a method.
 */
public enum ReferenceKind {
	/**
	 * A class or interface, such as a superclass, an instantiated class or a type in a descriptor.
	 */
	CLASS,

	/**
	 * A field, read or written by an instruction or a method handle.
	 */
	FIELD,

	/**
	 * A method or constructor, invoked by an instruction or a method handle.
	 */
	METHOD
}
