package de.raindancer118.damascium.ui;

import net.minecraft.client.gui.GuiGraphics;

/** The first thing on screen: steel that is forged into a pattern while the game loads. */
public final class LoadingView {
	private static final float MARK = 132;
	private static final float BAR = 240;
	private final Forge forge = new Forge();

	/** @param opacity below 1 while the next screen shows through */
	public void draw(GuiGraphics graphics, float progress, float opacity) {
		draw(graphics, progress, progress, "", opacity);
	}

	/** Everything else is loaded by then. @param total 0 as long as it is not known */
	public void drawShaders(GuiGraphics graphics, int done, int total) {
		draw(graphics, 1, total == 0 ? 0 : done / (float) total, total == 0 ? Words.of("loading.shaders") : Words.of("loading.shaderCount", done, total), 1);
	}

	/** @param forged how far the steel is, @param progress of the bar */
	private void draw(GuiGraphics graphics, float forged, float progress, String label, float opacity) {
		var canvas = new Canvas(graphics);
		forge.progress(forged);
		canvas.steel(forge, opacity);
		float middle = canvas.width / 2;
		float top = canvas.height / 2 - MARK / 2 - 16;
		canvas.mark(middle - MARK / 2, top, MARK, Look.fade(0xFFFFFFFF, opacity));
		float y = top + MARK + 40;
		canvas.box(middle - BAR / 2, y, BAR, 3, 1.5F, Look.fade(Look.LINE, opacity));
		canvas.box(middle - BAR / 2, y, Math.max(3, BAR * progress), 3, 1.5F, Look.fade(progress < 1 ? Look.EMBER : Look.STEEL, opacity));
		if (!label.isEmpty()) {
			// The pattern behind it would run through the letters
			float room = canvas.width(label, 14, Type.TEXT) + 24;
			canvas.box(middle - room / 2, y + 14, room, 28, 6, Look.fade(Look.GROUND, opacity));
		}
		canvas.centered(label, middle, y + 33, 14, Type.TEXT, Look.fade(Look.TEXT_SOFT, opacity));
		canvas.settle();
	}
}
