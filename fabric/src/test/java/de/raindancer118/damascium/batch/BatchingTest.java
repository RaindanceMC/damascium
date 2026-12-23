package de.raindancer118.damascium.batch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.HashSet;
import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.client.renderer.RenderBuffers;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

class BatchingTest {
	private static final String DISPATCHER = "net/minecraft/client/renderer/blockentity/BlockEntityRenderDispatcher";

	@BeforeAll
	static void start() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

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

	/** Minecraft has a buffer for all patterns, but that one wants their vertices. */
	@Test
	void patternsAreDrawnWithTheirCloth() {
		var buffers = new RenderBuffers(1).bufferSource();
		var batching = Batching.of(buffers);
		var patterns = Sheets.bannerSheet();
		batching.damascium$begin();
		var early = new HashSet<PartSink>();
		for (int banner = 0; banner < 2; banner++) {
			batching.damascium$next();
			batching.damascium$sink(RenderType.entitySolid(Sheets.BANNER_SHEET), false);
			early.add(batching.damascium$sink(patterns, true));
		}
		assertEquals(1, early.size());
		assertFalse(early.contains((PartSink) buffers.getBuffer(patterns)));
		// If something it lies on is drawn later, so is the pattern
		batching.damascium$next();
		assertSame(buffers.getBuffer(Sheets.chestSheet()), batching.damascium$sink(Sheets.chestSheet(), false));
		assertSame(buffers.getBuffer(patterns), batching.damascium$sink(patterns, true));
		// And those that were never told apart stay where Minecraft has them
		batching.damascium$next();
		assertSame(buffers.getBuffer(patterns), batching.damascium$sink(patterns, false));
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
