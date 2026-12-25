package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.shading.Shading;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LightLayer;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL13C;
import org.lwjgl.opengl.GL45C;

/** What a finished picture of the world gets without a shader pack: livelier colors, and light that shines out of what is bright. */
public final class Grading {
	/** Each has half the width of the one before, the first a quarter of the window's. */
	private static final int SIZES = 4;
	private static final int FIRST = 4;
	private static final float SOONER = 0.05F;

	private static final Sheet[] LIGHTS = new Sheet[SIZES];
	private static Program gather;
	private static Program shrink;
	private static Program spread;
	private static Program grade;
	/** For cards that cannot read what they draw to. */
	private static int copy;
	private static int copyWidth;
	private static int copyHeight;
	private static float day;
	private static boolean isGathered;

	private Grading() {}

	/** Looks for what shines, as long as the depth of the world is there. */
	public static void gather() {
		var game = Minecraft.getInstance();
		isGathered = Settings.get().bloom > 0 && !Shading.isOn() && game.level != null;
		if (!isGathered) {
			return;
		}
		if (gather == null) {
			gather = Program.interfacePart("gather");
			shrink = Program.interfacePart("shrink");
			spread = Program.interfacePart("spread");
		}
		var world = game.getMainRenderTarget();
		makeRoom(world.width, world.height);
		var eye = BlockPos.containing(game.gameRenderer.getMainCamera().getPosition());
		float height = (float) Math.cos(game.level.getSunAngle(1));
		float open = game.level.getBrightness(LightLayer.SKY, eye) / 15F;
		day += (Daylight.smooth(-0.05F, 0.25F, height) * open - day) * SOONER;

		RenderSystem.activeTexture(GL13C.GL_TEXTURE0 + 1);
		RenderSystem.bindTexture(world.getDepthTextureId());
		pass(gather, world.getColorTextureId(), world.width, world.height, LIGHTS[0], () -> {
			gather.set("Depth", 1);
			gather.set("Day", day);
		});
		RenderSystem.activeTexture(GL13C.GL_TEXTURE0 + 1);
		RenderSystem.bindTexture(0);
		for (int i = 1; i < SIZES; i++) {
			var from = LIGHTS[i - 1];
			pass(shrink, from.texture, from.width, from.height, LIGHTS[i], () -> {});
		}
		for (int i = SIZES - 1; i > 0; i--) {
			var from = LIGHTS[i];
			pass(spread, from.texture, from.width, from.height, LIGHTS[i - 1], () -> {
				RenderSystem.enableBlend();
				RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE);
			});
		}
		RenderSystem.disableBlend();
		RenderSystem.defaultBlendFunc();
		world.bindWrite(true);
	}

	/** When only the interface is missing. */
	public static void finish() {
		int vividness = Settings.get().vividness;
		if (Shading.isOn() || vividness == 0 && !isGathered) {
			return;
		}
		if (grade == null) {
			grade = Program.interfacePart("grade");
		}
		var world = Minecraft.getInstance().getMainRenderTarget();
		int picture = world.getColorTextureId();
		if (GL.getCapabilities().glTextureBarrier == 0) {
			picture = copy(world.width, world.height);
		} else {
			// Each pixel is read by nobody but the one that writes it
			GL45C.glTextureBarrier();
		}
		InterfacePainter.begin(grade);
		RenderSystem.disableBlend();
		RenderSystem.activeTexture(GL13C.GL_TEXTURE0 + 1);
		RenderSystem.bindTexture(isGathered ? LIGHTS[0].texture : 0);
		RenderSystem.activeTexture(GL13C.GL_TEXTURE0);
		RenderSystem.bindTexture(picture);
		grade.set("Picture", 0);
		grade.set("Light", 1);
		grade.set("Pixel", 1F / world.width, 1F / world.height);
		grade.set("Bloom", isGathered ? Settings.get().bloom / 100F : 0F);
		grade.set("Vividness", vividness / 100F);
		InterfacePainter.end();
		RenderSystem.activeTexture(GL13C.GL_TEXTURE0 + 1);
		RenderSystem.bindTexture(0);
		RenderSystem.activeTexture(GL13C.GL_TEXTURE0);
		RenderSystem.enableBlend();
		isGathered = false;
	}

	private static void pass(Program program, int texture, int width, int height, Sheet to, Runnable more) {
		to.bind();
		InterfacePainter.begin(program);
		RenderSystem.disableBlend();
		RenderSystem.activeTexture(GL13C.GL_TEXTURE0);
		RenderSystem.bindTexture(texture);
		program.set("Picture", 0);
		program.set("Pixel", 1F / width, 1F / height);
		more.run();
		InterfacePainter.end();
	}

	private static void makeRoom(int width, int height) {
		int w = Math.max(width / FIRST, 1);
		int h = Math.max(height / FIRST, 1);
		if (LIGHTS[0] != null && LIGHTS[0].width == w && LIGHTS[0].height == h) {
			return;
		}
		for (int i = 0; i < SIZES; i++) {
			if (LIGHTS[i] != null) {
				LIGHTS[i].delete();
			}
			LIGHTS[i] = new Sheet(Math.max(w >> i, 1), Math.max(h >> i, 1));
		}
	}

	private static int copy(int width, int height) {
		if (copy == 0) {
			copy = GL11C.glGenTextures();
		}
		RenderSystem.activeTexture(GL13C.GL_TEXTURE0);
		GlStateManager._bindTexture(copy);
		if (copyWidth == width && copyHeight == height) {
			GL11C.glCopyTexSubImage2D(GL11C.GL_TEXTURE_2D, 0, 0, 0, 0, 0, width, height);
		} else {
			copyWidth = width;
			copyHeight = height;
			GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_MIN_FILTER, GL11C.GL_NEAREST);
			GL11C.glCopyTexImage2D(GL11C.GL_TEXTURE_2D, 0, GL11C.GL_RGBA8, 0, 0, width, height, 0);
		}
		return copy;
	}
}
