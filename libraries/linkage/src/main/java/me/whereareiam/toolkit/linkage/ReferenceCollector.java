package me.whereareiam.toolkit.linkage;

import me.whereareiam.toolkit.linkage.model.LinkageReference;
import me.whereareiam.toolkit.linkage.type.ReferenceKind;
import me.whereareiam.toolkit.linkage.type.Requirement;
import org.jetbrains.annotations.NotNull;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ConstantDynamic;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;
import java.util.SortedSet;

/**
 * Collects what one class links against: its supertypes, declared member types, instruction operands, class and
 * method-handle constants, bootstrap methods and caught exceptions. Annotations and generic signatures are skipped
 * because the JVM does not link them, and so are members of array types, which every array has.
 *
 * <p>Each reference records what its instruction requires: whether a member is linked as static or instance
 * ({@code getstatic} and {@code invokestatic} against the others) and whether its owner must be a class or an
 * interface (a class or interface method reference, a superclass, an instantiated class or an implemented
 * interface).</p>
 */
final class ReferenceCollector extends ClassVisitor {
	private final SortedSet<LinkageReference> references;
	private String from = "";

	/**
	 * Creates a collector that adds to a set.
	 *
	 * @param references receives the references of every class the collector visits
	 */
	ReferenceCollector(@NotNull SortedSet<LinkageReference> references) {
		super(Opcodes.ASM9);
		this.references = references;
	}

	/**
	 * Adds the references of one class file.
	 *
	 * @param reader reader of the class file
	 */
	void collect(@NotNull ClassReader reader) {
		reader.accept(this, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
	}

	@Override
	public void visit(int version, int access, String name, String signature, String superName, String[] interfaces) {
		from = name;
		if (superName != null) addClass(superName, Requirement.CLASS);
		if (interfaces == null) return;

		for (String type : interfaces) addClass(type, Requirement.INTERFACE);
	}

	@Override
	public FieldVisitor visitField(int access, String name, String descriptor, String signature, Object value) {
		addType(Type.getType(descriptor));
		return null;
	}

	@Override
	public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
		addType(Type.getMethodType(descriptor));
		if (exceptions != null)
			for (String exception : exceptions) addClass(exception);
		return new MethodReferences();
	}

	private void addClass(String internalName, Requirement... requirements) {
		Set<Requirement> set = EnumSet.noneOf(Requirement.class);
		Collections.addAll(set, requirements);
		references.add(new LinkageReference(from, ReferenceKind.CLASS, internalName, "", set));
	}

	private void addType(Type type) {
		switch (type.getSort()) {
			case Type.OBJECT -> addClass(type.getInternalName());
			case Type.ARRAY -> addType(type.getElementType());
			case Type.METHOD -> {
				for (Type argument : type.getArgumentTypes()) addType(argument);
				addType(type.getReturnType());
			}
			default -> {
			}
		}
	}

	private void addField(String owner, String name, String descriptor, boolean isStatic) {
		addType(Type.getType(descriptor));
		if (owner.startsWith("[")) return;

		references.add(new LinkageReference(from, ReferenceKind.FIELD, owner, name + ":" + descriptor,
				EnumSet.of(isStatic ? Requirement.STATIC : Requirement.INSTANCE)));
	}

	private void addMethod(String owner, String name, String descriptor, boolean isStatic, boolean ownerIsInterface) {
		addType(Type.getMethodType(descriptor));
		if (owner.startsWith("[")) return;

		references.add(new LinkageReference(from, ReferenceKind.METHOD, owner, name + descriptor, EnumSet.of(
				isStatic ? Requirement.STATIC : Requirement.INSTANCE,
				ownerIsInterface ? Requirement.INTERFACE : Requirement.CLASS
		)));
	}

	private void addConstant(Object value) {
		if (value instanceof Type type) {
			addType(type);
			return;
		}
		if (value instanceof Handle handle) {
			addHandle(handle);
			return;
		}
		if (!(value instanceof ConstantDynamic constant)) return;

		addType(Type.getType(constant.getDescriptor()));
		addHandle(constant.getBootstrapMethod());
		for (int index = 0; index < constant.getBootstrapMethodArgumentCount(); index++)
			addConstant(constant.getBootstrapMethodArgument(index));
	}

	private void addHandle(Handle handle) {
		switch (handle.getTag()) {
			case Opcodes.H_GETSTATIC, Opcodes.H_PUTSTATIC -> addField(handle.getOwner(), handle.getName(), handle.getDesc(), true);
			case Opcodes.H_GETFIELD, Opcodes.H_PUTFIELD -> addField(handle.getOwner(), handle.getName(), handle.getDesc(), false);
			case Opcodes.H_INVOKESTATIC -> addMethod(handle.getOwner(), handle.getName(), handle.getDesc(), true, handle.isInterface());
			default -> addMethod(handle.getOwner(), handle.getName(), handle.getDesc(), false, handle.isInterface());
		}
	}

	/**
	 * Collects the references of a method's instructions.
	 */
	private final class MethodReferences extends MethodVisitor {
		private MethodReferences() {
			super(Opcodes.ASM9);
		}

		@Override
		public void visitTypeInsn(int opcode, String type) {
			if (opcode == Opcodes.NEW) {
				addClass(type, Requirement.CLASS);
				return;
			}

			addType(Type.getObjectType(type));
		}

		@Override
		public void visitFieldInsn(int opcode, String owner, String name, String descriptor) {
			addField(owner, name, descriptor, opcode == Opcodes.GETSTATIC || opcode == Opcodes.PUTSTATIC);
		}

		@Override
		public void visitMethodInsn(int opcode, String owner, String name, String descriptor, boolean isInterface) {
			addMethod(owner, name, descriptor, opcode == Opcodes.INVOKESTATIC, isInterface);
		}

		@Override
		public void visitInvokeDynamicInsn(String name, String descriptor, Handle bootstrapMethodHandle, Object... bootstrapMethodArguments) {
			addType(Type.getMethodType(descriptor));
			addHandle(bootstrapMethodHandle);
			for (Object argument : bootstrapMethodArguments) addConstant(argument);
		}

		@Override
		public void visitLdcInsn(Object value) {
			addConstant(value);
		}

		@Override
		public void visitMultiANewArrayInsn(String descriptor, int numDimensions) {
			addType(Type.getType(descriptor));
		}

		@Override
		public void visitTryCatchBlock(Label start, Label end, Label handler, String type) {
			if (type != null) addClass(type);
		}
	}
}
