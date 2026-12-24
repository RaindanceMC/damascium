package de.raindancer118.damascium.ui;

import java.util.List;

/**
 * How good and how much work the value below the mouse is, as bars like those for the reception of a phone. Stands next to the sheet,
 * or if the window is too small for that, below the row.
 */
final class Tip {
	/** Less if there is little to say */
	static final float WIDTH = 320;
	private static final float GAP = 12;
	private static final float PADDING = 14;
	private static final float SIZE = 14;
	private static final float LINE_HEIGHT = 20;
	private static final float BARS_HEIGHT = 24;
	private static final float BAR_WIDTH = 5;
	private static final float BAR_STEP = 8;
	private static final float LOWEST_BAR = 5;
	private static final float BAR_GROWTH = 3;
	/** Between the names and the bars, and between the bars and the text */
	private static final float APART = 20;
	private static final float BELOW_BARS = 6;
	/** The room for letters that reach below the line, which the last row does not need. */
	private static final float DESCENT = 7;
	/** Authors of shader packs have a lot to say. */
	private static final int MOST_LINES = 14;
	private static final double FADE = 0.1;
	/** Over the list it hides other rows, so passing by is not enough there. */
	private static final double PATIENCE = 0.35;

	/** @param lines that fit there */
	record Place(float x, float y, int lines, boolean isBeside) {}

	private Option<?> about;
	private long since;

	/** @param bars how many rows of them */
	static float height(int bars, int lines) {
		return 2 * PADDING + bars * BARS_HEIGHT + lines * LINE_HEIGHT + (bars == 0 ? 0 : lines > 0 ? BELOW_BARS : -DESCENT);
	}

	private static int fitting(float room, int bars, int lines) {
		int fit = lines;
		while (fit > 0 && height(bars, fit) > room) {
			fit--;
		}
		return fit;
	}

	/**
	 * @param sheet right edge of the settings
	 * @param left where the names of the settings begin
	 * @param top of the row
	 */
	static Place place(float width, float height, float sheet, float left, float top, float bottom, int bars, int lines) {
		if (width - sheet >= WIDTH + 2 * GAP) {
			int shown = fitting(height - 2 * GAP, bars, lines);
			return new Place(sheet + GAP, Math.clamp(top + 2, GAP, height - GAP - height(bars, shown)), shown, true);
		}
		float below = height - GAP - bottom;
		float above = top - GAP;
		boolean isBelow = height(bars, lines) <= below || below >= above;
		int shown = fitting(isBelow ? below : above, bars, lines);
		return new Place(left, isBelow ? bottom : top - height(bars, shown), shown, false);
	}

	/** @param row below the mouse, or null */
	void draw(Canvas canvas, Row<?, ?> row, double mouseX, float sheet) {
		var effect = row == null ? null : row.effect(mouseX);
		var text = row == null ? "" : row.option.about().text();
		if (effect == null && text.isBlank()) {
			about = null;
			return;
		}
		long now = System.nanoTime();
		int bars = effect == null ? 0 : effect.quality() == Effect.NONE ? 1 : 2;
		var all = lines(canvas, text, MOST_LINES);
		var place = place(canvas.width, canvas.height, sheet, row.left, Math.max(row.top, row.clipTop),
				Math.min(row.top + row.height(), row.clipBottom), bars, all.size());
		if (about == null || !place.isBeside && row.option != about) {
			since = now;
		}
		about = row.option;
		float opacity = (float) Math.clamp(((now - since) / 1e9 - (place.isBeside ? 0 : PATIENCE)) / FADE, 0, 1);
		if (opacity > 0) {
			draw(canvas, effect, bars, place.lines < all.size() ? lines(canvas, text, place.lines) : all, place, opacity);
		}
	}

	private static List<String> lines(Canvas canvas, String text, int most) {
		return text.isBlank() || most == 0 ? List.of() : canvas.lines(text, WIDTH - 2 * PADDING, SIZE, most);
	}

	private static void draw(Canvas canvas, Effect effect, int bars, List<String> lines, Place place, float opacity) {
		var quality = Words.of("effect.quality");
		var load = Words.of("effect.load");
		float names = Math.max(bars > 1 ? canvas.width(quality, SIZE, FontRaster.TEXT) : 0, canvas.width(load, SIZE, FontRaster.TEXT));
		float room = bars == 0 ? 0 : names + APART + Effect.MOST * BAR_STEP - (BAR_STEP - BAR_WIDTH);
		for (var line : lines) {
			room = Math.max(room, canvas.width(line, SIZE, FontRaster.TEXT));
		}
		canvas.box(place.x, place.y, (float) Math.ceil(room) + 2 * PADDING, height(bars, lines.size()), 6,
				Palette.fade(Palette.RAISED, opacity), Palette.fade(Palette.LINE_STRONG, opacity), 1);
		float left = place.x + PADDING;
		float y = place.y + PADDING;
		if (bars > 1) {
			bars(canvas, quality, effect.quality(), Palette.STEEL, left, left + names + APART, y, opacity);
			y += BARS_HEIGHT;
		}
		if (bars > 0) {
			bars(canvas, load, effect.load(), Palette.BLANK, left, left + names + APART, y, opacity);
			y += BARS_HEIGHT + BELOW_BARS;
		}
		for (var line : lines) {
			canvas.text(line, left, y + 15, SIZE, FontRaster.TEXT, Palette.fade(Palette.TEXT, opacity));
			y += LINE_HEIGHT;
		}
	}

	/** @param color of the bars, or blank for those that turn from green to red */
	private static void bars(Canvas canvas, String name, int level, int color, float left, float x, float y, float opacity) {
		float baseline = y + 17;
		canvas.text(name, left, baseline, SIZE, FontRaster.TEXT, Palette.fade(Palette.TEXT, opacity));
		for (int i = 0; i < Effect.MOST; i++) {
			float height = LOWEST_BAR + i * BAR_GROWTH;
			int lit = color == Palette.BLANK ? Palette.LOAD[i] : color;
			canvas.box(x + i * BAR_STEP, baseline - height, BAR_WIDTH, height, 1,
					Palette.fade(i < level ? lit : Palette.LINE_STRONG, i < level ? opacity : opacity * 0.4F));
		}
	}
}
