package de.raindancer118.damascium;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import de.raindancer118.damascium.mixin.Choice;
import de.raindancer118.damascium.platform.Platform;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.Remapper;
import org.objectweb.asm.tree.ClassNode;

/**
 * A dedicated server has no window, no graphics card and none of the classes for them. The first one that somebody asks for would stop it.
 */
class ServerTest {
	private static final String OWN = "de/raindancer118/damascium/";
	private static final List<String> NEVER_THERE = List.of("net/minecraft/client/", "com/mojang/blaze3d/", "org/lwjgl/");
	private final Map<String, Boolean> clients = new HashMap<>();

	@Test
	void loadsOnBothSides() throws IOException {
		assertEquals("*", json("fabric.mod.json").get("environment").getAsString());
	}

	@Test
	void nothingOnAServerAsksForTheClient() throws IOException {
		var from = new TreeMap<String, String>();
		var next = new ArrayDeque<String>();
		for (var start : onAServer()) {
			from.put(start, "");
			next.add(start);
		}
		assertTrue(from.size() > 30, "Only found " + from.size());
		var wrong = new TreeSet<String>();
		while (!next.isEmpty()) {
			var name = next.poll();
			for (var used : used(name)) {
				if (used.startsWith(OWN)) {
					if (from.putIfAbsent(used, name) == null) {
						next.add(used);
					}
				} else if (isClients(used)) {
					wrong.add(path(name, from) + " -> " + used);
				}
			}
		}
		assertEquals("", String.join("\n", wrong));
	}

	/** What is mixed in there, and what decides about it. */
	private static Set<String> onAServer() throws IOException {
		var all = new TreeSet<>(Set.of(Type.getInternalName(Choice.class), Type.getInternalName(Platform.class)));
		for (var config : json("fabric.mod.json").getAsJsonArray("mixins")) {
			var mixins = json(config.getAsString());
			if (mixins.has("mixins")) {
				var home = mixins.get("package").getAsString().replace('.', '/') + "/";
				mixins.getAsJsonArray("mixins").forEach(name -> all.add(home + name.getAsString().replace('.', '/')));
			}
		}
		return all;
	}

	private static String path(String name, Map<String, String> from) {
		var path = new StringBuilder(name.substring(OWN.length()));
		for (var before = from.get(name); !before.isEmpty(); before = from.get(before)) {
			path.insert(0, before.substring(OWN.length()) + " -> ");
		}
		return path.toString();
	}

	private static Set<String> used(String name) throws IOException {
		var used = new HashSet<String>();
		try (var stream = open(name)) {
			new ClassReader(stream).accept(new ClassRemapper(new ClassVisitor(Opcodes.ASM9) {}, new Remapper(Opcodes.ASM9) {
				@Override
				public String map(String type) {
					used.add(type);
					return type;
				}
			}), 0);
		}
		return used;
	}

	private boolean isClients(String name) {
		return NEVER_THERE.stream().anyMatch(name::startsWith)
				|| name.startsWith("net/minecraft/") && clients.computeIfAbsent(name, ServerTest::isMarked);
	}

	private static boolean isMarked(String name) {
		var type = new ClassNode();
		try (var stream = open(name)) {
			new ClassReader(stream).accept(type, ClassReader.SKIP_CODE);
		} catch (IOException unreadable) {
			throw new AssertionError(name, unreadable);
		}
		return type.visibleAnnotations != null && type.visibleAnnotations.stream()
				.anyMatch(mark -> mark.desc.equals(Type.getDescriptor(Environment.class))
						&& ((String[]) mark.values.get(1))[1].equals(EnvType.CLIENT.name()));
	}

	private static InputStream open(String name) throws IOException {
		var stream = ServerTest.class.getClassLoader().getResourceAsStream(name + ".class");
		if (stream == null) {
			throw new IOException("No " + name);
		}
		return stream;
	}

	/** Of us, because the loader has a file for itself as well. */
	private static JsonObject json(String file) throws IOException {
		for (var place : Collections.list(ServerTest.class.getClassLoader().getResources(file))) {
			try (var stream = place.openStream()) {
				var text = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
				if (text.contains("damascium")) {
					return JsonParser.parseString(text).getAsJsonObject();
				}
			}
		}
		throw new IOException("No " + file);
	}
}
