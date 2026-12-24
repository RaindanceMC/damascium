package de.raindancer118.damascium.ui;

import com.mojang.blaze3d.systems.RenderSystem;
import de.raindancer118.damascium.engine.InterfacePainter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import org.joml.Vector3f;

/**
 * Draws a screen in its own units: 1 unit is 1 window pixel at GUI scale 3, and grows with it. Minecraft's grid is as coarse as the GUI
 * scale, here every edge and letter lands on a whole window pixel instead. Made anew for every frame.
 *
 * <p>All places and sizes are in units, all colours are ARGB. The place of a text is the left end of its baseline.
 */
final class Canvas {
	/** The layouts are made for at least this many units, in smaller windows the units shrink. */
	private static final float MIN_WIDTH_UNITS = 960;
	private static final float MIN_HEIGHT_UNITS = 540;
	/** Minecraft's own font is as high as this at its normal size. */
	private static final float MINECRAFT_FONT_SIZE = 10;
	/** A pane of glass is drawn as if the window was so many pixels of its texture high. */
	private static final float GLASS_HEIGHT_TEXELS = 54;
	/** The corners of the texture are so wide, out of 16. Only what lies between them is stretched. */
	private static final int GLASS_CORNER_TEXELS = 7;

	final GuiGraphics graphics;
	/** Window pixels per unit. */
	final float unit;
	final float width;
	final float height;
	private final float guiScale;
	private boolean isTextPending;

	Canvas(GuiGraphics graphics) {
		this.graphics = graphics;
		var window = Minecraft.getInstance().getWindow();
		guiScale = (float) window.getGuiScale();
		unit = pixelsPerUnit();
		width = window.getWidth() / unit;
		height = window.getHeight() / unit;
	}

	private static float pixelsPerUnit() {
		var window = Minecraft.getInstance().getWindow();
		float wanted = Math.max(1, (float) window.getGuiScale() / 3);
		float fitting = Math.min(window.getWidth() / MIN_WIDTH_UNITS, window.getHeight() / MIN_HEIGHT_UNITS);
		return Math.max(0.5F, Math.min(wanted, fitting));
	}

	/** From Minecraft's GUI coordinates to units. */
	static double toUnits(double gui) {
		return gui * Minecraft.getInstance().getWindow().getGuiScale() / pixelsPerUnit();
	}

	static double toGui(double units) {
		return units * pixelsPerUnit() / Minecraft.getInstance().getWindow().getGuiScale();
	}

	/** @return a whole number of window pixels */
	private float toPixels(float units) {
		return Math.round(units * unit);
	}

	/** Shapes are drawn at once, text is collected. Keeps both in the order they were asked for. */
	void flushText() {
		if (isTextPending) {
			graphics.flush();
			isTextPending = false;
		}
	}

	void box(float x, float y, float w, float h, float radius, int fill) {
		box(x, y, w, h, radius, fill, 0, 0);
	}

	void box(float x, float y, float w, float h, float radius, int fill, int edge, float edgeWidth) {
		flushText();
		float left = toPixels(x);
		float top = toPixels(y);
		InterfacePainter.box(left, top, toPixels(x + w) - left, toPixels(y + h) - top, radius * unit, fill, edge,
				edgeWidth == 0 ? 0 : Math.max(1, Math.round(edgeWidth * unit)));
	}

	/** The whole window as a sheet of steel. */
	void steel(SteelForge forge) {
		steel(forge, 0, 0, 0, 1);
	}

	/** Leaves an area around the middle plain, so that something can stand there. The pattern begins to show {@code fade} further out. */
	void steel(SteelForge forge, float plainWidth, float plainHeight, float fade, float opacity) {
		flushText();
		var window = Minecraft.getInstance().getWindow();
		float pixel = Math.max(window.getWidth() / SteelForge.WIDTH, window.getHeight() / SteelForge.HEIGHT);
		InterfacePainter.steel(pixel, forge.blows(), new Vector3f(plainWidth / 2, plainHeight / 2, fade).mul(unit), opacity);
	}

	/** The D of Damascium. */
	void mark(float x, float y, float size, int color) {
		flushText();
		InterfacePainter.mark(toPixels(x), toPixels(y), toPixels(size), color);
	}

	/**
	 * @param texture with its first row at the bottom
	 * @param shade 1 for the picture as it is, less for a darker one
	 */
	void picture(int texture, float x, float y, float w, float h, float shade) {
		flushText();
		InterfacePainter.still(texture, toPixels(x), toPixels(y), toPixels(w), toPixels(h), shade);
	}

	/** One big pane of Minecraft's glass from there to the right edge. Only its middle gets longer, so its pixels stay square. */
	void glass(float left) {
		flushText();
		var window = Minecraft.getInstance().getWindow();
		var sprite = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS)
				.apply(ResourceLocation.withDefaultNamespace("block/glass"));
		int size = sprite.contents().width();
		int corner = size * GLASS_CORNER_TEXELS / 16;
		int middle = size - 2 * corner;
		int atlasWidth = Math.round(size / (sprite.getU1() - sprite.getU0()));
		int atlasHeight = Math.round(size / (sprite.getV1() - sprite.getV0()));
		int right = window.getWidth();
		int bottom = window.getHeight();
		int from = (int) toPixels(left);
		int edge = Math.max(1, Math.round(bottom / GLASS_HEIGHT_TEXELS)) * GLASS_CORNER_TEXELS;
		int[] x = {from, from + edge, right - edge, right};
		int[] y = {0, edge, bottom - edge, bottom};
		int[] part = {0, corner, corner + middle};
		int[] length = {corner, middle, corner};
		var pose = graphics.pose();
		pose.pushPose();
		pose.scale(1 / guiScale, 1 / guiScale, 1);
		RenderSystem.enableBlend();
		for (int row = 0; row < 3; row++) {
			for (int column = 0; column < 3; column++) {
				graphics.blit(InventoryMenu.BLOCK_ATLAS, x[column], y[row], x[column + 1] - x[column], y[row + 1] - y[row],
						sprite.getU0() * atlasWidth + part[column], sprite.getV0() * atlasHeight + part[row], length[column], length[row],
						atlasWidth, atlasHeight);
			}
		}
		pose.popPose();
	}

	/**
	 * Letters that our fonts lack are drawn by Minecraft's own one, together with the rest of their text.
	 *
	 * @return the width of the text
	 */
	float text(String text, float x, float baseline, float size, FontRaster type, int color) {
		float length = width(text, size, type);
		// Minecraft takes a text that is nearly invisible for one without an opacity, and draws it opaque
		if (color >>> 24 < 4 || text.isEmpty()) {
			return length;
		}
		var cut = type.cutFor(size, unit);
		boolean isCovered = cut.covers(text);
		float scale = unit / guiScale * (isCovered ? 1 : size / MINECRAFT_FONT_SIZE);
		var pose = graphics.pose();
		pose.pushPose();
		pose.translate(toPixels(x) / guiScale, toPixels(baseline) / guiScale, 0);
		pose.scale(scale, scale, 1);
		// Minecraft puts the baseline 7 below the given position
		var font = isCovered ? cut.font() : Minecraft.getInstance().font;
		font.drawInBatch(text, 0, -7, color, false, pose.last().pose(), graphics.bufferSource(), Font.DisplayMode.NORMAL, 0,
				LightTexture.FULL_BRIGHT);
		pose.popPose();
		isTextPending = true;
		return length;
	}

	float width(String text, float size, FontRaster type) {
		var cut = type.cutFor(size, unit);
		return cut.covers(text) ? cut.font().getSplitter().stringWidth(text)
				: Minecraft.getInstance().font.width(text) * size / MINECRAFT_FONT_SIZE;
	}

	void centered(String text, float middle, float baseline, float size, FontRaster type, int color) {
		text(text, middle - width(text, size, type) / 2, baseline, size, type, color);
	}

	void rightAligned(String text, float right, float baseline, float size, FontRaster type, int color) {
		text(text, right - width(text, size, type), baseline, size, type, color);
	}

	/** Cuts off with an ellipsis what does not fit. */
	String ellipsize(String text, float room, float size, FontRaster type) {
		if (width(text, size, type) <= room) {
			return text;
		}
		int fits = 0;
		int tooLong = text.length();
		while (tooLong - fits > 1) {
			int middle = (fits + tooLong) / 2;
			if (width(text.substring(0, middle).stripTrailing() + "…", size, type) > room) {
				tooLong = middle;
			} else {
				fits = middle;
			}
		}
		return text.substring(0, fits).stripTrailing() + "…";
	}

	/**
	 * Breaks a text between its words.
	 *
	 * @param maxLines the last one ends with an ellipsis if there is more to say
	 */
	List<String> wrap(String text, float room, float size, int maxLines) {
		var lines = new ArrayList<String>();
		var line = "";
		var words = text.strip().split("\\s+");
		for (int i = 0; i < words.length; i++) {
			var longer = line.isEmpty() ? words[i] : line + " " + words[i];
			if (line.isEmpty() || width(longer, size, FontRaster.TEXT) <= room) {
				line = longer;
			} else if (lines.size() == maxLines - 1) {
				// Too long now, so it gets its ellipsis below
				line += " " + String.join(" ", Arrays.asList(words).subList(i, words.length));
				break;
			} else {
				lines.add(line);
				line = words[i];
			}
		}
		lines.add(line);
		lines.replaceAll(each -> ellipsize(each, room, size, FontRaster.TEXT));
		return lines;
	}

	void icon(Icon icon, float x, float y, float size, int color) {
		text(icon.text, x, y + size, size, FontRaster.ICONS, color);
	}

	/** Whatever {@code content} draws outside of the given box is cut off. */
	void clip(float x, float y, float w, float h, Runnable content) {
		flushText();
		int left = (int) toPixels(x);
		int top = (int) toPixels(y);
		int right = (int) toPixels(x + w);
		int bottom = (int) toPixels(y + h);
		RenderSystem.enableScissor(left, Minecraft.getInstance().getWindow().getHeight() - bottom, Math.max(0, right - left),
				Math.max(0, bottom - top));
		content.run();
		flushText();
		RenderSystem.disableScissor();
	}
}
