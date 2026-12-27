package de.raindancer118.damascium.sending;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import net.minecraft.network.Connection;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;

/** Whatever changes the way packets take has to come after those that still wait. Each version of Minecraft has other methods for that. */
class BeforeTest {
	private static final Set<String> CHANGES = Set.of("pipeline", "close", "config", "syncAfterConfigurationChange");

	/** @param neighbour one from the same jar */
	private static ClassNode read(Class<?> neighbour, String name) throws IOException {
		var node = new ClassNode();
		try (var file = neighbour.getResourceAsStream("/" + name + ".class")) {
			new ClassReader(file).accept(node, 0);
		}
		return node;
	}

	@Test
	@SuppressWarnings("unchecked")
	void nothingOvertakesAPacket() throws IOException {
		var changing = new TreeSet<String>();
		for (var method : read(Connection.class, Connection.class.getName().replace('.', '/')).methods) {
			// Those that are static make the connection
			if ((method.access & (Opcodes.ACC_STATIC | Opcodes.ACC_SYNTHETIC)) != 0) {
				continue;
			}
			for (var instruction : method.instructions) {
				if (instruction instanceof MethodInsnNode call && CHANGES.contains(call.name)
						&& (call.owner.startsWith("io/netty/channel/") || call.owner.endsWith("/Connection"))) {
					changing.add(method.name);
				}
			}
		}
		assertTrue(changing.size() >= 6, changing::toString);
		var known = new TreeSet<String>();
		for (var method : read(BeforeTest.class, "de/raindancer118/damascium/mixin/sending/ConnectionMixin").methods) {
			if (!method.name.equals("damascium$before")) {
				continue;
			}
			for (var annotation : method.visibleAnnotations) {
				for (var name : (List<String>) annotation.values.get(annotation.values.indexOf("method") + 1)) {
					known.add(name.replaceAll("\\(.*", ""));
				}
			}
		}
		changing.removeAll(known);
		assertEquals(Set.of(), changing);
	}
}
