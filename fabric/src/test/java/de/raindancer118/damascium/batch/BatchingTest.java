package de.raindancer118.damascium.batch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

class BatchingTest {
	private static final String DISPATCHER = "net/minecraft/client/renderer/blockentity/BlockEntityRenderDispatcher";

	/**
	 * Whoever goes through block entities has to say where one ends. Without that a whole room is one thing whose order counts, and every
	 * sign needs draws of its own.
	 */
	@Test
	void everyLoopTellsBlockEntitiesApart() throws IOException {
		for (var type : List.of("mixin/LevelRendererMixin", "shading/Shadow")) {
			var loops = methods(type).stream().filter(method -> calls(method, DISPATCHER, "render") >= 0).toList();
			assertEquals(1, loops.size(), type);
			int next = calls(loops.getFirst(), "de/raindancer118/damascium/batch/Batching", "damascium$next");
			assertTrue(next >= 0 && next < calls(loops.getFirst(), DISPATCHER, "render"), type);
		}
	}

	@Test
	void buffersThatDoNotCollectAreLeftAlone() {
		var plain = Batching.of(type -> null);
		plain.damascium$begin();
		plain.damascium$next();
		assertFalse(plain.damascium$collects());
		plain.damascium$end();
	}

	private static List<MethodNode> methods(String type) throws IOException {
		var node = new ClassNode();
		try (var stream = BatchingTest.class.getResourceAsStream("/de/raindancer118/damascium/" + type + ".class")) {
			new ClassReader(stream).accept(node, 0);
		}
		return node.methods;
	}

	/** @return where the method is called for the first time, or -1 */
	private static int calls(MethodNode from, String owner, String name) {
		for (int i = 0; i < from.instructions.size(); i++) {
			if (from.instructions.get(i) instanceof MethodInsnNode call && call.owner.equals(owner) && call.name.equals(name)) {
				return i;
			}
		}
		return -1;
	}
}
