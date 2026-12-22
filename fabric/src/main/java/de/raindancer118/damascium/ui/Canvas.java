package de.raindancer118.damascium.ui;

import com.mojang.blaze3d.systems.RenderSystem;
import de.raindancer118.damascium.engine.Painter;
import java.util.Arrays;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;

/**
 * Draws a screen in its own units: 1 unit is 1 window pixel at GUI scale 3, and grows with it. Minecraft's grid is as
 * coarse as the GUI scale, here every edge and letter lands on a whole window pixel instead.
 */
final class Canvas {
	/** The layouts are made for at least this many units. */
	private static final float LEAST_WIDTH = 960;
	private static final float LEAST_HEIGHT = 540;

	final GuiGraphics graphics;
	final float unit;
	final float width;
	final float height;
	private final float guiScale;
	private boolean textWaiting;

	Canvas(GuiGraphics graphics) {
		this.graphics = graphics;
		var window = Minecraft.getInstance().getWindow();
		guiScale = (float) window.getGuiScale();
		unit = unit();
		width = window.getWidth() / unit;
		height = window.getHeight() / unit;
	}

	private static float unit() {
		var window = Minecraft.getInstance().getWindow();
		float wanted = Math.max(1, (float) window.getGuiScale() / 3);
		return Math.max(0.5F, Math.min(wanted, Math.min(window.getWidth() / LEAST_WIDTH, window.getHeight() / LEAST_HEIGHT)));
	}

	/** From Minecraft's GUI coordinates to units. */
	static double toUnits(double gui) {
		return gui * Minecraft.getInstance().getWindow().getGuiScale() / unit();
	}

	static double toGui(double units) {
		return units * unit() / Minecraft.getInstance().getWindow().getGuiScale();
	}

	private float snap(float units) {
		return Math.round(units * unit);
	}

	/** Shapes are drawn at once, text is collected. Keeps both in the order they were asked for. */
	void settle() {
		if (textWaiting) {
			graphics.flush();
			textWaiting = false;
		}
	}

	void box(float x, float y, float w, float h, float radius, int fill) {
		box(x, y, w, h, radius, fill, 0, 0);
	}

	void box(float x, float y, float w, float h, float radius, int fill, int edge, float edgeWidth) {
		settle();
		float left = snap(x);
		float top = snap(y);
		Painter.box(left, top, snap(x + w) - left, snap(y + h) - top, radius * unit, fill, edge, edgeWidth == 0 ? 0 : Math.max(1, Math.round(edgeWidth * unit)));
	}

	void steel(Forge forge, float opacity) {
		settle();
		Painter.steel(unit, forge.blows(), opacity);
	}

	void mark(float x, float y, float size, int color) {
		settle();
		Painter.mark(snap(x), snap(y), snap(size), color);
	}

	void still(int texture, float x, float y, float w, float h, float shade) {
		settle();
		Painter.still(texture, snap(x), snap(y), snap(w), snap(h), shade);
	}

	float text(String text, float x, float baseline, float size, Type type, int color) {
		float length = width(text, size, type);
		if (color >>> 24 < 4 || text.isEmpty()) {
			return length;
		}
		var cut = type.at(size, unit);
		boolean covered = cut.covers(text);
		float scale = unit / guiScale * (covered ? 1 : size / 10);
		var pose = graphics.pose();
		pose.pushPose();
		pose.translate(snap(x) / guiScale, snap(baseline) / guiScale, 0);
		pose.scale(scale, scale, 1);
		// Minecraft puts the baseline 7 below the given position
		(covered ? cut.font() : Minecraft.getInstance().font).drawInBatch(text, 0, -7, color, false, pose.last().pose(), graphics.bufferSource(),
			Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
		pose.popPose();
		textWaiting = true;
		return length;
	}

	float width(String text, float size, Type type) {
		var cut = type.at(size, unit);
		return cut.covers(text) ? cut.font().getSplitter().stringWidth(text) : Minecraft.getInstance().font.width(text) * size / 10;
	}

	void centered(String text, float middle, float baseline, float size, Type type, int color) {
		text(text, middle - width(text, size, type) / 2, baseline, size, type, color);
	}

	void rightAligned(String text, float right, float baseline, float size, Type type, int color) {
		text(text, right - width(text, size, type), baseline, size, type, color);
	}

	/** Cuts off with an ellipsis what does not fit. */
	String fit(String text, float room, float size, Type type) {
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
	 * @param most lines, the last one ends with dots if there is more to say
	 * @return the y below the last line
	 */
	float paragraph(String text, float x, float baseline, float room, float size, float lineHeight, int most, int color) {
		var line = new StringBuilder();
		int left = most;
		var words = text.split(" ");
		for (int i = 0; i < words.length; i++) {
			var word = words[i];
			if (!line.isEmpty() && width(line + " " + word, size, Type.TEXT) > room) {
				if (--left == 0) {
					line.append(' ').append(String.join(" ", Arrays.asList(words).subList(i, words.length)));
					break;
				}
				text(line.toString(), x, baseline, size, Type.TEXT, color);
				baseline += lineHeight;
				line.setLength(0);
			}
			line.append(line.isEmpty() ? "" : " ").append(word);
		}
		text(fit(line.toString(), room, size, Type.TEXT), x, baseline, size, Type.TEXT, color);
		return baseline + lineHeight;
	}

	void icon(Icon icon, float x, float y, float size, int color) {
		text(icon.text, x, y + size, size, Type.ICONS, color);
	}

	void clip(float x, float y, float w, float h, Runnable content) {
		settle();
		int left = (int) snap(x);
		int top = (int) snap(y);
		int right = (int) snap(x + w);
		int bottom = (int) snap(y + h);
		RenderSystem.enableScissor(left, Minecraft.getInstance().getWindow().getHeight() - bottom, Math.max(0, right - left), Math.max(0, bottom - top));
		content.run();
		settle();
		RenderSystem.disableScissor();
	}
}
