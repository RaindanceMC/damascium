package de.raindancer118.damascium.helpers;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import de.raindancer118.damascium.Settings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

/**
 * A crosshair of the player's own. It is painted once, with a pixel for each one of the monitor, and then drawn like the one of Minecraft,
 * so it costs the same.
 */
public final class Crosshair {
	/** In the order of the setting. The first one is a picture of Minecraft or a resource pack. */
	public enum Shape {
		MINECRAFT, CROSS, CROSS_AND_DOT, TEE, DOT, CIRCLE, CIRCLE_AND_DOT
	}

	/** Behind the first one, which turns the colors behind it around like Minecraft does. */
	public static final int[] COLORS = {0, 0xFFFFFF, 0xFFE14D, 0xFF9A3D, 0xFF4A4A, 0xFF6EC7, 0x9C7BFF, 0x4DA3FF, 0x46E6E6, 0x5BEB6B};
	/** The bar that shows when the next hit is as strong as possible begins below so many units. */
	private static final int ROOM_ABOVE_BAR = 7;
	private static final ResourceLocation PLACE = ResourceLocation.fromNamespaceAndPath("damascium", "crosshair");

	/** What the picture was painted for. */
	private static int paintedShape;
	private static int paintedSize;
	private static int paintedGap;
	private static int paintedWidth;
	private static int paintedScale;

	private Crosshair() {}

	/**
	 * @param x and y of the unit in the middle
	 * @return false if Minecraft has to draw its own
	 */
	public static boolean draw(GuiGraphics graphics, int x, int y) {
		var settings = Settings.get();
		if (settings.crosshair == 0) {
			return false;
		}
		int scale = Math.max(1, (int) Math.round(Minecraft.getInstance().getWindow().getGuiScale()));
		int reach = reach(settings.crosshair, settings.crosshairSize, settings.crosshairGap);
		int side = 2 * reach + 1;
		if (settings.crosshair != paintedShape || settings.crosshairSize != paintedSize || settings.crosshairGap != paintedGap
				|| settings.crosshairWidth != paintedWidth || scale != paintedScale) {
			paintedShape = settings.crosshair;
			paintedSize = settings.crosshairSize;
			paintedGap = settings.crosshairGap;
			paintedWidth = settings.crosshairWidth;
			paintedScale = scale;
			paint(side * scale);
		}
		int color = COLORS[settings.crosshairColor];
		if (settings.crosshairColor > 0) {
			RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
					GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
			graphics.setColor((color >> 16 & 255) / 255F, (color >> 8 & 255) / 255F, (color & 255) / 255F, 1);
		}
		graphics.blit(PLACE, x - reach, y - reach, 0, 0, side, side, side, side);
		if (settings.crosshairColor > 0) {
			graphics.setColor(1, 1, 1, 1);
			// As Minecraft has set it, the bar below comes next
			RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.ONE_MINUS_DST_COLOR, GlStateManager.DestFactor.ONE_MINUS_SRC_COLOR,
					GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
		}
		return true;
	}

	/** @return how many units farther down the bar below it has to be */
	public static int moreRoom() {
		var settings = Settings.get();
		return settings.crosshair == 0 ? 0
				: Math.max(0, reach(settings.crosshair, settings.crosshairSize, settings.crosshairGap) - ROOM_ABOVE_BAR);
	}

	/** @return how many units it needs on each side of the one in the middle */
	static int reach(int shape, int size, int gap) {
		return switch (Shape.values()[shape]) {
			case DOT -> size / 2 + 1;
			case CIRCLE, CIRCLE_AND_DOT -> size + gap + 1;
			default -> size + Math.max(0, gap - 1);
		};
	}

	private static void paint(int side) {
		var image = new NativeImage(side, side, false);
		for (int y = 0; y < side; y++) {
			for (int x = 0; x < side; x++) {
				int light = Math.round(255 * coverage(Shape.values()[paintedShape], paintedSize, paintedGap, paintedWidth, paintedScale,
						x + 0.5 - side / 2.0, y + 0.5 - side / 2.0));
				// Colors that are multiplied already fit both ways of blending
				image.setPixelRGBA(x, y, light * 0x01010101);
			}
		}
		Minecraft.getInstance().getTextureManager().register(PLACE, new DynamicTexture(image));
	}

	/**
	 * @param size and gap in units of the interface, {@code width} in percent of one of them
	 * @param scale pixels in a unit
	 * @param x and y of the middle of a pixel, in pixels from the middle of the crosshair
	 * @return how much of the pixel belongs to it, from 0 to 1
	 */
	static float coverage(Shape shape, int size, int gap, int width, int scale, double x, double y) {
		double half = lineWidth(width, scale) / 2.0;
		double away = Math.hypot(x, y);
		boolean isInDot = Math.abs(x) < half && Math.abs(y) < half;
		return switch (shape) {
			case MINECRAFT -> 0;
			case DOT -> covered(size * scale / 4.0 - away);
			case CIRCLE -> covered(half - Math.abs(away - (size + gap) * scale));
			case CIRCLE_AND_DOT -> isInDot ? 1 : covered(half - Math.abs(away - (size + gap) * scale));
			default -> {
				double begin = gap == 0 ? -1 : (gap - 0.5) * scale;
				double end = (Math.max(0, gap - 1) + size + 0.5) * scale;
				boolean isInArm = isWithin(x, y, half, begin, end)
						|| isWithin(y, x, half, begin, end) && !(shape == Shape.TEE && y < -half);
				yield isInArm || isInDot && shape == Shape.CROSS_AND_DOT ? 1 : 0;
			}
		};
	}

	private static boolean isWithin(double along, double beside, double half, double begin, double end) {
		return Math.abs(beside) < half && Math.abs(along) > begin && Math.abs(along) < end;
	}

	/** @param inside how many pixels something is within the edge */
	private static float covered(double inside) {
		return (float) Math.clamp(inside + 0.5, 0, 1);
	}

	/** As many pixels as the unit in the middle has, or some more or fewer on both sides of it. Otherwise the edges would be blurred. */
	static int lineWidth(int percent, int scale) {
		int beside = (int) Math.round(scale * (100 - percent) / 200.0);
		int width = scale - 2 * beside;
		return width > 0 ? width : width + 2;
	}
}
