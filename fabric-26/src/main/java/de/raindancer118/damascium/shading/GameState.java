package de.raindancer118.damascium.shading;

import static org.lwjgl.opengl.GL45C.*;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.mojang.renderpearl.backend.opengl.GlDevice;
import com.mojang.renderpearl.backend.opengl.GlTexture;
import com.mojang.renderpearl.backend.opengl.GlTextureView;
import com.mojang.renderpearl.frontend.FrontendGpuDevice;
import de.raindancer118.damascium.engine.Engine;
import de.raindancer118.damascium.engine.GlState;
import java.util.Arrays;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.PreferredGraphicsApi;
import net.minecraft.client.renderer.texture.TextureAtlas;
import org.joml.Matrix4f;

/**
 * What Minecraft 1.21.1 kept for the next draw and told everybody: textures, fog and colors. Since 1.21.5 each draw brings its own, so
 * whoever draws with a pack puts them here first.
 */
final class GameState {
	/** For everything that has no texture matrix of its own. What Minecraft draws brings its own in a buffer, see {@link Sources}. */
	private static final Matrix4f NO_MOVE = new Matrix4f();
	private static final float[] WHITE = {1, 1, 1, 1};
	private static final float LINE_WIDTH = 1;

	/** By unit: what is drawn, the tint of what is hurt, and the light. */
	private static final int[] TEXTURES = new int[TextureUnits.LIGHT + 1];
	private static final int[] SAMPLERS = new int[TEXTURES.length];
	private static final float[] FOG = new float[4];
	private static float fogStart;
	private static float fogEnd = Float.MAX_VALUE;

	private GameState() {}

	/** A player can choose Vulkan instead, and no pack knows what to do with that. */
	static boolean isOpenGl() {
		return backend() instanceof GlDevice;
	}

	/** Whether there is terrain that a pack can draw. Minecraft's own does not know any packs. */
	static boolean hasTerrain() {
		return isOpenGl() && Engine.canDrawForPacks();
	}

	private static Object backend() {
		return ((FrontendGpuDevice) RenderSystem.getDevice()).backend;
	}

	/** Why no pack can be drawn with. */
	static String obstacle() {
		if (isOpenGl() && Engine.isOutOfRoom()) {
			return "This graphics card cannot take all of the terrain. Start the game again, with a lower render distance";
		}
		if (isOpenGl()) {
			return "Shader packs need the abilities of OpenGL 4.5, this graphics card has " + glGetString(GL_VERSION);
		}
		boolean isUndecided = Minecraft.getInstance().options.preferredGraphicsBackend().get() == PreferredGraphicsApi.DEFAULT;
		return "Shader packs need OpenGL. "
				+ (isUndecided ? "Restart the game, then it uses that" : "Choose it in the video settings of Minecraft");
	}

	/** What OpenGL says about itself. Without it nothing is drawn, but a pack can still show its settings. */
	static String text(int name) {
		return isOpenGl() ? glGetString(name) : "4.6";
	}

	/** What Minecraft has just worked out for this picture. */
	static void setFog(float start, float end, float red, float green, float blue, float alpha) {
		fogStart = start;
		fogEnd = end;
		FOG[0] = red;
		FOG[1] = green;
		FOG[2] = blue;
		FOG[3] = alpha;
	}

	static float getShaderFogStart() {
		return fogStart;
	}

	static float getShaderFogEnd() {
		return fogEnd;
	}

	static float[] getShaderFogColor() {
		return FOG;
	}

	static Matrix4f getTextureMatrix() {
		return NO_MOVE;
	}

	static float[] getShaderColor() {
		return WHITE;
	}

	static float getShaderLineWidth() {
		return LINE_WIDTH;
	}

	static int getShaderTexture(int unit) {
		return TEXTURES[unit];
	}

	/** Those of the last picture may be deleted by now. */
	static void forgetTextures() {
		Arrays.fill(TEXTURES, 0);
	}

	/** @param sampler 0 for how the texture itself wants to be read */
	static void setTexture(int unit, int texture, int sampler) {
		TEXTURES[unit] = texture;
		SAMPLERS[unit] = sampler;
	}

	/**
	 * The blocks and their light, for terrain.
	 *
	 * @return the texture of the blocks
	 */
	static int setTerrain() {
		var game = Minecraft.getInstance();
		var blocks = game.getTextureManager().getTexture(TextureAtlas.LOCATION_BLOCKS);
		int id = GameTextures.id(blocks);
		setTexture(TextureUnits.ALBEDO, id, sampler(blocks.sampler()));
		setLight(game.gameRenderer.lightmap());
		return id;
	}

	static void setLight(GpuTextureView light) {
		setTexture(TextureUnits.LIGHT, id(light.texture()), sampler(RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR)));
	}

	static int sampler(com.mojang.renderpearl.api.textures.GpuSampler sampler) {
		return ((com.mojang.renderpearl.backend.opengl.GlSampler) sampler).getId();
	}

	/** Puts what {@link #getShaderTexture} says where the programs look for it. */
	static void bindTexture(int unit) {
		GlState._activeTexture(GL_TEXTURE0 + unit);
		GlState._bindTexture(TEXTURES[unit]);
		glBindSampler(unit, SAMPLERS[unit]);
	}

	static int id(GpuTexture texture) {
		return ((GlTexture) texture).glId();
	}

	/** The one that draws into both textures of a target. */
	static int framebuffer(RenderTarget target) {
		var device = (GlDevice) backend();
		return device.frameBufferCache().getFbo(device.directStateAccess(), List.of((GlTextureView) target.getColorTextureView()),
				(GlTextureView) target.getDepthTextureView());
	}

	/** With Vulkan nobody has bound anything else. */
	static void bind(RenderTarget target) {
		if (isOpenGl()) {
			GlState._glBindFramebuffer(GL_FRAMEBUFFER, framebuffer(target));
			GlState._viewport(0, 0, target.width, target.height);
		}
	}

	/** Minecraft has its own mask for each texture of a target, but packs set them all at once. */
	static void restoreColorMasks() {
		for (int i = 0; i < GlState.COLOR_MASK.length; i++) {
			int mask = GlState.COLOR_MASK[i];
			glColorMaski(i, (mask & 1) != 0, (mask & 2) != 0, (mask & 4) != 0, (mask & 8) != 0);
		}
	}

	/** Once the pack is done. While it draws, all its textures mix like the only one that Minecraft knows. */
	static void restoreBlending() {
		Blending.restore();
		for (int i = 1; i < GlState.COLOR_MASK.length; i++) {
			if (GlState.BLEND_ENABLE[i]) {
				glEnablei(GL_BLEND, i);
			} else {
				glDisablei(GL_BLEND, i);
			}
		}
	}

	static void depthMask(boolean on) {
		GlState._depthMask(on);
	}

	static void depthFunc(int function) {
		GlState._depthFunc(function);
	}

	static void enableDepthTest() {
		GlState._enableDepthTest();
	}

	static void enableCull() {
		GlState._enableCull();
	}

	static void disableCull() {
		GlState._disableCull();
	}

	/** For all textures of a pack, see {@link #restoreBlending}. */
	static void enableBlend() {
		GlState._enableBlend(0);
		glEnable(GL_BLEND);
	}

	static void disableBlend() {
		GlState._disableBlend(0);
		glDisable(GL_BLEND);
	}

	static void blendFuncSeparate(int source, int target, int sourceAlpha, int targetAlpha) {
		GlState._blendFuncSeparate(source, target, sourceAlpha, targetAlpha);
	}
}
