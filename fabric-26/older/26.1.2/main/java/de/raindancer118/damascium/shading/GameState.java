package de.raindancer118.damascium.shading;

import static org.lwjgl.opengl.GL45C.*;

import com.mojang.blaze3d.opengl.GlCommandEncoder;
import com.mojang.blaze3d.opengl.GlDevice;
import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.opengl.GlTexture;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import de.raindancer118.damascium.engine.Engine;
import java.util.Arrays;
import net.minecraft.client.Minecraft;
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

	/** Whether there is terrain that a pack can draw. Minecraft's own does not know any packs. */
	static boolean hasTerrain() {
		return Engine.canDrawForPacks();
	}

	/** Why no pack can be drawn with. */
	static String obstacle() {
		return Engine.isOutOfRoom()
				? "This graphics card cannot take all of the terrain. Start the game again, with a lower render distance"
				: "Shader packs need the abilities of OpenGL 4.5, this graphics card has " + glGetString(GL_VERSION);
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
		setTexture(TextureUnits.ALBEDO, id, sampler(blocks.getSampler()));
		setLight(game.gameRenderer.lightmap());
		return id;
	}

	static void setLight(GpuTextureView light) {
		setTexture(TextureUnits.LIGHT, id(light.texture()), sampler(RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR)));
	}

	static int sampler(com.mojang.blaze3d.textures.GpuSampler sampler) {
		return ((com.mojang.blaze3d.opengl.GlSampler) sampler).getId();
	}

	/** Puts what {@link #getShaderTexture} says where the programs look for it. */
	static void bindTexture(int unit) {
		GlStateManager._activeTexture(GL_TEXTURE0 + unit);
		GlStateManager._bindTexture(TEXTURES[unit]);
		glBindSampler(unit, SAMPLERS[unit]);
	}

	static int id(GpuTexture texture) {
		return ((GlTexture) texture).glId();
	}

	/** The one that draws into both textures of a target. */
	static int framebuffer(RenderTarget target) {
		var device = (GlDevice) RenderSystem.getDevice().backend;
		return ((GlTexture) target.getColorTexture()).getFbo(device.directStateAccess(), target.getDepthTexture());
	}

	static void bind(RenderTarget target) {
		GlStateManager._glBindFramebuffer(GL_FRAMEBUFFER, framebuffer(target));
		GlStateManager._viewport(0, 0, target.width, target.height);
	}

	/** Minecraft only binds a program if it used another one last. */
	static void forgetProgram() {
		((GlCommandEncoder) ((GlDevice) RenderSystem.getDevice().backend).createCommandEncoder()).lastProgram = null;
	}

	static void depthMask(boolean on) {
		GlStateManager._depthMask(on);
	}

	static void depthFunc(int function) {
		GlStateManager._depthFunc(function);
	}

	static void enableDepthTest() {
		GlStateManager._enableDepthTest();
	}

	static void enableCull() {
		GlStateManager._enableCull();
	}

	static void disableCull() {
		GlStateManager._disableCull();
	}

	static void enableBlend() {
		GlStateManager._enableBlend();
	}

	static void disableBlend() {
		GlStateManager._disableBlend();
	}

	static void blendFuncSeparate(int source, int target, int sourceAlpha, int targetAlpha) {
		GlStateManager._blendFuncSeparate(source, target, sourceAlpha, targetAlpha);
	}
}
