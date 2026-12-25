package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.shading.Shading;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.texture.TextureAtlas;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL14C;

/**
 * Draws the world of a shader pack with fewer pixels than the window has and enlarges the finished picture, the interface keeps all of
 * them. A pack that knows how can do that itself, from several pictures in a row. Without a pack most of the time does not depend on the
 * number of pixels, half of them in each direction saved 5 %.
 */
public final class ScaledWorld {
	private static RenderTarget small;
	private static boolean active;
	/** The pack has already drawn into the window. */
	private static boolean isEnlarged;
	/** The atlas that picks its texture sizes for the enlarged picture, and by how much. */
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
		var window = Minecraft.getInstance().getMainRenderTarget();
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

	/** @param whole keep all pixels this time */
	public static void begin(LevelRenderer renderer, boolean whole) {
		int percent = Settings.get().shaderResolution;
		if (percent == 100 || whole || !Shading.isOn()) {
			if (small != null) {
				var window = Minecraft.getInstance().getWindow();
				small.destroyBuffers();
				small = null;
				renderer.resize(window.getWidth(), window.getHeight());
				sharpen(0);
			}
			return;
		}
		var main = Minecraft.getInstance().getMainRenderTarget();
		int width = size(main.width, percent);
		int height = size(main.height, percent);
		if (small == null || small.width != width || small.height != height) {
			if (small != null) {
				small.destroyBuffers();
			}
			small = new TextureTarget(width, height, true, Minecraft.ON_OSX);
			small.setFilterMode(GL11C.GL_LINEAR);
		}
		var outlines = renderer.entityTarget();
		if (outlines != null && (outlines.width != width || outlines.height != height)) {
			renderer.resize(width, height);
		}
		sharpen((float) (Math.log(percent / 100.0) / Math.log(2)));
		active = true;
		isEnlarged = false;
		small.bindWrite(true);
	}

	public static void end() {
		if (!active) {
			return;
		}
		active = false;
		Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
		if (!isEnlarged) {
			InterfacePainter.enlarge(small.getColorTextureId());
		}
	}

	/** Textures would be chosen for the small picture and look washed out in the large one. */
	private static void sharpen(float by) {
		int atlas = Minecraft.getInstance().getModelManager().getAtlas(TextureAtlas.LOCATION_BLOCKS).getId();
		if (atlas != sharpened || by != sharpenedBy) {
			sharpened = atlas;
			sharpenedBy = by;
			RenderSystem.bindTexture(atlas);
			GL11C.glTexParameterf(GL11C.GL_TEXTURE_2D, GL14C.GL_TEXTURE_LOD_BIAS, by);
		}
	}
}
