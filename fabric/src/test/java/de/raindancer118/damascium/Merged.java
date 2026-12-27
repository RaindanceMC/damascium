package de.raindancer118.damascium;

import java.io.IOException;
import java.util.function.Consumer;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Type;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.SimpleRemapper;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.transformer.meta.MixinMerged;

/** Mixin's own mark cannot be written down in Java, only added to a finished class. */
public final class Merged {
	private Merged() {}

	/** @return a copy whose methods with a $ in their name seem to come from another mod */
	public static Class<?> of(Class<?> type) throws IOException {
		return of(type, "other.StateMixin", node -> {});
	}

	/** @return the class the way it looks once all mixins are in it. Pieces of a method have no mark. */
	static ClassNode node(Class<?> type, String mixin) throws IOException {
		var node = new ClassNode();
		try (var in = type.getResourceAsStream(type.getName().replaceAll(".*\\.", "") + ".class")) {
			new ClassReader(in).accept(node, 0);
		}
		for (var method : node.methods) {
			if (method.name.contains("$") && !method.name.startsWith("lambda$") && !method.name.startsWith("mixinextras$")) {
				var mark = method.visitAnnotation(Type.getDescriptor(MixinMerged.class), true);
				mark.visit("mixin", mixin);
				mark.visit("priority", 1000);
			}
		}
		return node;
	}

	static Class<?> of(Class<?> type, String mixin, Consumer<ClassNode> more) throws IOException {
		var node = node(type, mixin);
		more.accept(node);
		var writer = new ClassWriter(0);
		var name = "merged." + type.getSimpleName();
		// NeoForge empties classes of a mod that another loader brings
		node.accept(new ClassRemapper(writer, new SimpleRemapper(node.name, name.replace('.', '/'))));
		return new ClassLoader(type.getClassLoader()) {
			Class<?> define(byte[] code) {
				return defineClass(name, code, 0, code.length);
			}
		}.define(writer.toByteArray());
	}
}
