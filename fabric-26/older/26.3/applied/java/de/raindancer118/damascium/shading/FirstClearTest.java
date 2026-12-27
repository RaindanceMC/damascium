package de.raindancer118.damascium.shading;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.renderpearl.api.device.BackendCreationException;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.backend.opengl.GlTexture;
import de.raindancer118.damascium.Bare;
import de.raindancer118.damascium.vulkan.Software;
import java.util.Arrays;
import java.util.stream.Stream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import org.joml.Vector4f;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.system.MemoryStack;

/** What Minecraft does to its picture before it draws the world. */
class FirstClearTest {
	private static final int BEFORE = 0x33;
	private static LevelRenderer world;
	private static RenderTarget picture;

	@BeforeAll
	static void open() throws BackendCreationException {
		Software.openGl();
		picture = new TextureTarget("picture", 1, 1, Software.COLOR, Software.DEPTH);
		world = Bare.make(LevelRenderer.class);
		// Who has the picture is up to the version
		for (var owner : new Class<?>[] {GameRenderer.class, Minecraft.class}) {
			if (has(owner, RenderTarget.class) && has(LevelRenderer.class, owner)) {
				var game = Bare.make(owner);
				Bare.put(game, owner, RenderTarget.class, picture);
				Bare.put(world, LevelRenderer.class, owner, game);
			}
		}
	}

	private static boolean has(Class<?> owner, Class<?> kind) {
		return Stream.of(owner.getDeclaredFields()).anyMatch(field -> field.getType() == kind);
	}

	@AfterEach
	void withoutPack() throws ReflectiveOperationException {
		use(null);
	}

	private static void use(Pipeline pack) throws ReflectiveOperationException {
		var field = Shading.class.getDeclaredField("pipeline");
		field.setAccessible(true);
		field.set(null, pack);
	}

	/** The only part of drawing the world that takes nothing but a color. */
	private static void clear() throws ReflectiveOperationException {
		fill(picture.getColorTexture(), GL11C.GL_RGBA, GL11C.GL_UNSIGNED_BYTE);
		fill(picture.getDepthTexture(), GL11C.GL_DEPTH_COMPONENT, GL11C.GL_FLOAT);
		var first = Stream.of(LevelRenderer.class.getDeclaredMethods())
				.filter(method -> Arrays.equals(method.getParameterTypes(), new Class<?>[] {Vector4f.class})).findFirst().orElseThrow();
		first.setAccessible(true);
		first.invoke(world, new Vector4f(1, 1, 1, 1));
	}

	private static void fill(GpuTexture texture, int format, int type) {
		try (var stack = MemoryStack.stackPush()) {
			GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, ((GlTexture) texture).glId());
			GL11C.glTexSubImage2D(GL11C.GL_TEXTURE_2D, 0, 0, 0, 1, 1, format, type, stack.malloc(4).putInt(0, 0x01010101 * BEFORE));
		}
	}

	private static int look(GpuTexture texture, int format, int type) {
		try (var stack = MemoryStack.stackPush()) {
			var data = stack.malloc(4);
			GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, ((GlTexture) texture).glId());
			GL11C.glGetTexImage(GL11C.GL_TEXTURE_2D, 0, format, type, data);
			return data.getInt(0);
		}
	}

	private static int red() {
		return look(picture.getColorTexture(), GL11C.GL_RGBA, GL11C.GL_UNSIGNED_BYTE) & 0xFF;
	}

	/** Which end is the far one is up to the version. */
	private static boolean isDepthCleared() {
		float depth = Float.intBitsToFloat(look(picture.getDepthTexture(), GL11C.GL_DEPTH_COMPONENT, GL11C.GL_FLOAT));
		return depth == 0 || depth == 1;
	}

	@Test
	void withoutAPackEverythingIsCleared() throws ReflectiveOperationException {
		clear();
		assertEquals(0xFF, red());
		assertTrue(isDepthCleared());
	}

	@Test
	void withAPackTheColorStays() throws ReflectiveOperationException {
		use(Bare.make(Pipeline.class));
		clear();
		assertEquals(BEFORE, red());
		assertTrue(isDepthCleared());
	}
}
