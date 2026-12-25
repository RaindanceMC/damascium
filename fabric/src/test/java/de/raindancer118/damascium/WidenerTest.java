package de.raindancer118.damascium;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.JarURLConnection;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;

class WidenerTest {
	private static final int CLOSED = Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC;

	/** NeoForge compiles Minecraft again, and javac refuses an override that is less open than what it overrides. */
	@Test
	void opensOverridesToo() throws IOException {
		var opened = new HashMap<String, HashSet<String>>();
		for (var line : Files.readAllLines(Path.of("src/main/resources/damascium.accesswidener"))) {
			var words = line.split("\\s+");
			if (words.length == 5 && words[1].equals("method") && !words[3].equals("<init>")) {
				opened.computeIfAbsent(words[2], owner -> new HashSet<>()).add(words[3] + words[4]);
			}
		}
		assertTrue(opened.size() > 10, "Only found " + opened.size());

		var classes = minecraft();
		var closed = new TreeSet<String>();
		for (var type : classes.values()) {
			for (var parent = classes.get(type.superName); parent != null; parent = classes.get(parent.superName)) {
				var names = opened.get(parent.name);
				if (names == null) {
					continue;
				}
				for (var method : type.methods) {
					if (names.contains(method.name + method.desc) && (method.access & (Opcodes.ACC_PUBLIC | CLOSED)) == 0
							&& isInherited(parent, method.name, method.desc)) {
						closed.add("accessible method " + type.name + " " + method.name + " " + method.desc);
					}
				}
			}
		}
		assertEquals(new TreeSet<>(), closed);
	}

	/** Lithium replaces these with private ones, which Mixin refuses if they are open. The game would not start with it. */
	@Test
	void leavesFluidsClosed() throws IOException {
		assertEquals(List.of(), Files.readAllLines(Path.of("src/main/resources/damascium.accesswidener")).stream()
				.filter(line -> line.startsWith("accessible method net/minecraft/world/level/material/FlowingFluid ")).toList());
	}

	private static boolean isInherited(ClassNode type, String name, String descriptor) {
		return type.methods.stream()
				.anyMatch(method -> method.name.equals(name) && method.desc.equals(descriptor) && (method.access & CLOSED) == 0);
	}

	private static HashMap<String, ClassNode> minecraft() throws IOException {
		var url = WidenerTest.class.getClassLoader().getResource("net/minecraft/world/level/biome/Climate.class");
		var classes = new HashMap<String, ClassNode>();
		var jar = ((JarURLConnection) url.openConnection()).getJarFile();
		for (var entry : jar.stream().filter(entry -> entry.getName().endsWith(".class")).toList()) {
			var node = new ClassNode();
			try (var stream = jar.getInputStream(entry)) {
				new ClassReader(stream).accept(node, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG);
			}
			classes.put(node.name, node);
		}
		return classes;
	}
}
