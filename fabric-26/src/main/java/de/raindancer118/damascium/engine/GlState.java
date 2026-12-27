package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.backend.opengl.GlDevice;
import com.mojang.renderpearl.backend.opengl.GlStateManager;
import com.mojang.renderpearl.frontend.FrontendGpuDevice;
import java.nio.ByteBuffer;
import org.lwjgl.opengl.GL33C;

/**
 * What Minecraft believes to be set in OpenGL. Until 26.3 its own class did all this for everybody, now each device has its own, and what
 * it does not keep in mind goes straight to OpenGL. The names are the ones from before. Only for OpenGL, with Vulkan nobody may touch this
 * class.
 */
public final class GlState {
	private static final GlStateManager GAME = ((GlDevice) ((FrontendGpuDevice) RenderSystem.getDevice()).backend).stateManager();
	public static final GlStateManager.BlendState BLEND = GAME.blend;
	/** For each texture that is drawn into. */
	public static final boolean[] BLEND_ENABLE = GAME.blendEnable;
	/** For each texture that is drawn into, a bit per channel. */
	public static final int[] COLOR_MASK = GAME.COLOR_MASK;
	public static final GlStateManager.DepthState DEPTH = GAME.depth;
	public static final GlStateManager.CullState CULL = GAME.cull;

	private GlState() {}

	public static void _disableScissorTest() {
		GAME._disableScissorTest();
	}

	public static void _enableDepthTest() {
		GAME._enableDepthTest();
	}

	public static void _disableDepthTest() {
		GAME._disableDepthTest();
	}

	public static void _depthFunc(int function) {
		GAME._depthFunc(function);
	}

	public static void _depthMask(boolean on) {
		GAME._depthMask(on);
	}

	public static void _colorMask(int channels) {
		GAME._colorMask(channels);
	}

	public static void _enableBlend(int target) {
		GAME._enableBlend(target);
	}

	public static void _disableBlend(int target) {
		GAME._disableBlend(target);
	}

	public static void _blendFuncSeparate(int source, int target, int sourceAlpha, int targetAlpha) {
		GAME._blendFuncSeparate(source, target, sourceAlpha, targetAlpha);
	}

	public static void _enableCull() {
		GAME._enableCull();
	}

	public static void _disableCull() {
		GAME._disableCull();
	}

	public static void _disablePolygonOffset() {
		GAME._disablePolygonOffset();
	}

	public static void _polygonOffset(float factor, float units) {
		GAME._polygonOffset(factor, units);
	}

	public static void _activeTexture(int unit) {
		GAME._activeTexture(unit);
	}

	public static void _bindTexture(int id) {
		GAME._bindTexture(id);
	}

	public static int _genTexture() {
		return GAME._genTexture();
	}

	public static void _glBindFramebuffer(int target, int id) {
		GAME._glBindFramebuffer(target, id);
	}

	public static int glGenFramebuffers() {
		return GL33C.glGenFramebuffers();
	}

	public static void _glFramebufferTexture2D(int target, int attachment, int kind, int texture, int level) {
		GL33C.glFramebufferTexture2D(target, attachment, kind, texture, level);
	}

	public static int _glGenVertexArrays() {
		return GL33C.glGenVertexArrays();
	}

	public static void _glBindVertexArray(int id) {
		GL33C.glBindVertexArray(id);
	}

	public static void _glUseProgram(int id) {
		GL33C.glUseProgram(id);
	}

	public static void _polygonMode(int faces, int mode) {
		GL33C.glPolygonMode(faces, mode);
	}

	public static void _viewport(int x, int y, int width, int height) {
		GL33C.glViewport(x, y, width, height);
	}

	public static void _texParameter(int target, int name, int value) {
		GL33C.glTexParameteri(target, name, value);
	}

	public static void _texImage2D(int target, int level, int kept, int width, int height, int border, int format, int type,
			ByteBuffer pixels) {
		GL33C.glTexImage2D(target, level, kept, width, height, border, format, type, pixels);
	}
}
