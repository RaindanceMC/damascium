package de.raindancer118.damascium.shading;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.device.BackendCreationException;
import de.raindancer118.damascium.Bare;
import de.raindancer118.damascium.engine.PackTerrain;
import de.raindancer118.damascium.vulkan.Software;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.Queue;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.client.renderer.chunk.ChunkSectionLayerGroup;
import net.minecraft.util.thread.BlockableEventLoop;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.lwjgl.opengl.GL11C;

/** Nearly everything is drawn while Minecraft has a render pass open, and then the graphics card takes no other orders. */
class BrokenPackTest {
	private RenderTarget picture;
	/** What the game does before the next picture. */
	private final Queue<Runnable> later = new ArrayDeque<>();

	@BeforeEach
	void open() throws BackendCreationException, ReflectiveOperationException {
		Software.openGl();
		picture = new TextureTarget("picture", 1, 1, Software.COLOR, Software.DEPTH);
		var game = Bare.make(Minecraft.class);
		var renderer = Bare.make(GameRenderer.class);
		Bare.put(renderer, GameRenderer.class, RenderTarget.class, picture);
		Bare.put(game, Minecraft.class, GameRenderer.class, renderer);
		Bare.put(game, BlockableEventLoop.class, Queue.class, later);
		put(Minecraft.class, "instance", game);
		put(Frame.class, "pipeline", Bare.make(Pipeline.class));
		put(Frame.class, "isPainting", true);
	}

	@AfterEach
	void close() throws ReflectiveOperationException {
		put(Minecraft.class, "instance", null);
		put(Frame.class, "pipeline", null);
		put(Frame.class, "isPainting", false);
		put(Shading.class, "problem", null);
		picture.destroyBuffers();
	}

	private static void put(Class<?> owner, String name, Object value) throws ReflectiveOperationException {
		var field = owner.getDeclaredField(name);
		field.setAccessible(true);
		field.set(null, value);
	}

	@Test
	void leavesTheRestOfThePictureToMinecraft() {
		// There is nothing in this pack to draw with
		breaksIn(() -> Frame.draw(null, List.of(), null));
	}

	/** Minecraft asks for it on its own, without the frame of the pack around it. */
	@Test
	void terrainDoesTheSame() throws ReflectiveOperationException {
		var terrain = Bare.make(PackTerrain.class);
		put(PackTerrain.class, "current", terrain);
		breaksIn(() -> terrain.draw(ChunkSectionLayerGroup.OPAQUE));
		assertNull(PackTerrain.current());
	}

	private void breaksIn(Runnable drawing) {
		var target = picture;
		try (var pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "world",
				RenderPassLayouts.COLOR_DEPTH, target.getColorTextureView(), Optional.empty(), target.getDepthTextureView(),
				OptionalDouble.of(1))) {
			drawing.run();
		}
		assertFalse(Frame.isDrawing());
		assertNotNull(Shading.problem());
		assertEquals(1, later.size(), "messages to the player");
		float[] depth = new float[1];
		GameState.bind(picture);
		GL11C.glReadPixels(0, 0, 1, 1, GL11C.GL_DEPTH_COMPONENT, GL11C.GL_FLOAT, depth);
		assertEquals(0, depth[0]);
	}
}
