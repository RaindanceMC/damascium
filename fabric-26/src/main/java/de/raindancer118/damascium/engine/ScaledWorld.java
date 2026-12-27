package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.renderpearl.backend.opengl.GlSampler;
import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.engine.ScreenPass.Read;
import de.raindancer118.damascium.shading.Shading;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlas;
import org.lwjgl.opengl.GL14C;
import org.lwjgl.opengl.GL33C;

/**
 * Draws the world of a shader pack with fewer pixels than the window has and enlarges the finished picture, the interface keeps all of
 * them. A pack that knows how can do that itself, from several pictures in a row. Without a pack most of the time does not depend on the
 * number of pixels.
 */
public final class ScaledWorld {
	private static RenderTarget small;
	private static boolean active;
	/** What the sky draws into, null for the window. */
	private static RenderTarget ofSky;
	/** The pack has already drawn into the window. */
	private static boolean isEnlarged;
	private static ScreenPass enlarge;
	/** What the blocks are read with. It picks its texture sizes for the enlarged picture, and by how much. */
	private static int sharpened;
	private static float sharpenedBy;

	private ScaledWorld() {}

	/** @return where the world is drawn right now, null for Minecraft's own target */
	public static RenderTarget target() {
		return active ? small : null;
	}

	/** @return the picture that belongs to the window. The caller draws the finished world into it, nobody has to enlarge it any more */
	public static RenderTarget enlarging() {
		isEnlarged = true;
		return window();
	}

	/** @return the picture that belongs to the window, no matter where the world is drawn right now */
	public static RenderTarget window() {
		boolean before = active;
		active = false;
		var window = Minecraft.getInstance().gameRenderer.mainRenderTarget();
		active = before;
		return window;
	}

	/** @return how many of the window's pixels the world has along each side, 1 for all of them */
	public static float scale() {
		return active ? (float) small.width / window().width : 1;
	}

	static int size(int pixels, int percent) {
		return Math.max(1, Math.round(pixels * percent / 100F));
	}

	/** Before the world is drawn. */
	public static void begin() {
		choose();
		if (target() != ofSky) {
			ofSky = target();
			// Up to 26.3 it keeps the picture that it was made for
			Minecraft.getInstance().gameRenderer.gameRenderState().levelRenderState.shouldResetSkyRenderer = true;
		}
	}

	/** A panorama keeps all of its pixels. */
	private static void choose() {
		var game = Minecraft.getInstance();
		int percent = Settings.get().shaderResolution;
		active = false;
		if (percent == 100 || !Shading.isOn() || game.gameRenderer.mainCamera().isPanoramicMode()) {
			if (small != null) {
				small.destroyBuffers();
				small = null;
				sharpen(0);
			}
			return;
		}
		var from = window();
		int width = size(from.width, percent);
		int height = size(from.height, percent);
		if (small == null || small.width != width || small.height != height) {
			if (small != null) {
				small.destroyBuffers();
			}
			small = new TextureTarget("Small world", width, height, from.getColorTexture().getFormat(), from.getDepthTexture().getFormat());
		}
		sharpen((float) (Math.log(percent / 100.0) / Math.log(2)));
		active = true;
		isEnlarged = false;
	}

	/** Before the hand and everything else that belongs to the window. */
	public static void end() {
		if (!active) {
			return;
		}
		active = false;
		if (!isEnlarged) {
			var window = window();
			if (enlarge == null) {
				enlarge = ScreenPass.plain("enlarge", window.getColorTexture().getFormat(), "Picture");
			}
			enlarge.draw(window.getColorTextureView(), null, Read.smooth(small.getColorTextureView()));
		}
	}

	/** Textures would be chosen for the small picture and look washed out in the large one. */
	private static void sharpen(float by) {
		var blocks = Minecraft.getInstance().getTextureManager().getTexture(TextureAtlas.LOCATION_BLOCKS);
		int sampler = blocks.sampler() instanceof GlSampler known ? known.getId() : 0;
		if (sampler == sharpened && by == sharpenedBy) {
			return;
		}
		if (sampler != sharpened) {
			setBias(sharpened, 0);
		}
		setBias(sampler, by);
		sharpened = sampler;
		sharpenedBy = by;
	}

	/** @param sampler may be gone by now */
	private static void setBias(int sampler, float by) {
		if (sampler != 0 && GL33C.glIsSampler(sampler)) {
			GL33C.glSamplerParameterf(sampler, GL14C.GL_TEXTURE_LOD_BIAS, by);
		}
	}
}
