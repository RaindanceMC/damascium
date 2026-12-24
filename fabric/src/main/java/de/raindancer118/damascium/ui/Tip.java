package de.raindancer118.damascium.ui;

import java.util.List;

/**
 * How good and how much work the value below the mouse is, as bars like those for the reception of a phone. Stands next to the sheet, or if
 * the window is too small for that, below the row.
 */
final class Tip {
	/** At most. It is narrower if there is little to say. */
	static final float WIDTH = 320;
	private static final float GAP = 12;
	private static final float PADDING = 14;
	private static final float TEXT_SIZE = 14;
	private static final float LINE_HEIGHT = 20;
	private static final float BARS_HEIGHT = 24;
	private static final float BAR_WIDTH = 5;
	private static final float BAR_STEP = 8;
	private static final float SHORTEST_BAR = 5;
	private static final float BAR_GROWTH = 3;
	/** Between the names and their bars. */
	private static final float COLUMN_GAP = 20;
	/** Between the bars and the text. */
	private static final float GAP_BELOW_BARS = 6;
	/** The room for letters that reach below the line, which the last row does not need. */
	private static final float DESCENT = 7;
	/** Authors of shader packs have a lot to say. */
	private static final int MAX_LINES = 14;
	private static final double FADE_SECONDS = 0.1;
	/** Over the list it hides other rows, so passing by is not enough there. */
	private static final double DELAY_SECONDS = 0.35;

	/**
	 * Where it stands.
	 *
	 * @param lines that fit there
	 * @param isBeside whether it is next to the sheet instead of over the list
	 */
	record Place(float x, float y, int lines, boolean isBeside) {}

	private Option<?> shownOption;
	/** Nanoseconds. */
	private long shownSince;

	/** @param bars how many rows of them */
	static float height(int bars, int lines) {
		float belowBars = lines > 0 ? GAP_BELOW_BARS : -DESCENT;
		return 2 * PADDING + bars * BARS_HEIGHT + lines * LINE_HEIGHT + (bars == 0 ? 0 : belowBars);
	}

	private static int fittingLines(float room, int bars, int lines) {
		int fit = lines;
		while (fit > 0 && height(bars, fit) > room) {
			fit--;
		}
		return fit;
	}

	/**
	 * Beside the sheet if the window is wide enough, otherwise below the row or above it, wherever more fits.
	 *
	 * @param sheet right edge of the settings
	 * @param left where the names of the settings begin
	 * @param top of the row
	 */
	static Place place(float width, float height, float sheet, float left, float top, float bottom, int bars, int lines) {
		if (width - sheet >= WIDTH + 2 * GAP) {
			int shown = fittingLines(height - 2 * GAP, bars, lines);
			return new Place(sheet + GAP, Math.clamp(top + 2, GAP, height - GAP - height(bars, shown)), shown, true);
		}
		float below = height - GAP - bottom;
		float above = top - GAP;
		boolean isBelow = height(bars, lines) <= below || below >= above;
		int shown = fittingLines(isBelow ? below : above, bars, lines);
		return new Place(left, isBelow ? bottom : top - height(bars, shown), shown, false);
	}

	/** @param row below the mouse, or null */
	void draw(Canvas canvas, Row<?, ?> row, double mouseX, float sheet) {
		var effect = row == null ? null : row.effect(mouseX);
		var text = row == null ? "" : row.option.about().text();
		if (effect == null && text.isBlank()) {
			shownOption = null;
			return;
		}
		long now = System.nanoTime();
		int bars = effect == null ? 0 : effect.rows();
		var all = wrap(canvas, text, MAX_LINES);
		var place = place(canvas.width, canvas.height, sheet, row.left, Math.max(row.top, row.clipTop),
				Math.min(row.top + row.height(), row.clipBottom), bars, all.size());
		if (shownOption == null || !place.isBeside && row.option != shownOption) {
			shownSince = now;
		}
		shownOption = row.option;
		float opacity = (float) Math.clamp(((now - shownSince) / 1e9 - (place.isBeside ? 0 : DELAY_SECONDS)) / FADE_SECONDS, 0, 1);
		if (opacity > 0) {
			drawBox(canvas, effect, bars, place.lines < all.size() ? wrap(canvas, text, place.lines) : all, place, opacity);
		}
	}

	private static List<String> wrap(Canvas canvas, String text, int maxLines) {
		return text.isBlank() || maxLines == 0 ? List.of() : canvas.wrap(text, WIDTH - 2 * PADDING, TEXT_SIZE, maxLines);
	}

	private static void drawBox(Canvas canvas, Effect effect, int bars, List<String> lines, Place place, float opacity) {
		var quality = Words.of("effect.quality");
		var load = Words.of("effect.load");
		float names = Math.max(bars > 1 ? canvas.width(quality, TEXT_SIZE, FontRaster.TEXT) : 0,
				canvas.width(load, TEXT_SIZE, FontRaster.TEXT));
		float room = bars == 0 ? 0 : names + COLUMN_GAP + Effect.MAX_BARS * BAR_STEP - (BAR_STEP - BAR_WIDTH);
		for (var line : lines) {
			room = Math.max(room, canvas.width(line, TEXT_SIZE, FontRaster.TEXT));
		}
		canvas.box(place.x, place.y, (float) Math.ceil(room) + 2 * PADDING, height(bars, lines.size()), 6,
				Palette.fade(Palette.RAISED, opacity), Palette.fade(Palette.LINE_STRONG, opacity), 1);
		float left = place.x + PADDING;
		float y = place.y + PADDING;
		if (bars > 1) {
			drawBars(canvas, quality, effect.quality(), Palette.STEEL, left, left + names + COLUMN_GAP, y, opacity);
			y += BARS_HEIGHT;
		}
		if (bars > 0) {
			drawBars(canvas, load, effect.load(), Palette.TRANSPARENT, left, left + names + COLUMN_GAP, y, opacity);
			y += BARS_HEIGHT + GAP_BELOW_BARS;
		}
		for (var line : lines) {
			canvas.text(line, left, y + 15, TEXT_SIZE, FontRaster.TEXT, Palette.fade(Palette.TEXT, opacity));
			y += LINE_HEIGHT;
		}
	}

	/** @param color of the bars, or {@link Palette#TRANSPARENT} for those that turn from green to red */
	private static void drawBars(Canvas canvas, String name, int level, int color, float left, float x, float y, float opacity) {
		float baseline = y + 17;
		canvas.text(name, left, baseline, TEXT_SIZE, FontRaster.TEXT, Palette.fade(Palette.TEXT, opacity));
		for (int i = 0; i < Effect.MAX_BARS; i++) {
			float height = SHORTEST_BAR + i * BAR_GROWTH;
			int lit = Palette.fade(color == Palette.TRANSPARENT ? Palette.LOAD_BARS[i] : color, opacity);
			int unlit = Palette.fade(Palette.LINE_STRONG, opacity * 0.4F);
			canvas.box(x + i * BAR_STEP, baseline - height, BAR_WIDTH, height, 1, i < level ? lit : unlit);
		}
	}
}
