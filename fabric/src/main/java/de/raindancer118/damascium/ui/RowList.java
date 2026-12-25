package de.raindancer118.damascium.ui;

import java.util.List;
import java.util.stream.Stream;

/** The rows of the open page in their groups: puts them below each other, scrolls and draws them, and knows which one is pointed at. */
final class RowList {
	private static final float GROUP_GAP = 28;
	private static final float SCROLLBAR_WIDTH = 4;
	private static final float MIN_SCROLLBAR_HEIGHT = 24;

	/** After this time two thirds of the way are done. */
	private static final float SCROLL_SECONDS = 0.05F;

	private List<List<Row<?, ?>>> groups = List.of();
	private float scroll;
	/** Where the wheel wants to go. */
	private float wantedScroll;
	private long lastDrawn;
	private float maxScroll;
	private Row<?, ?> pointedAt;

	void setGroups(List<List<Row<?, ?>>> groups) {
		this.groups = groups;
		setScroll(0);
		pointedAt = null;
	}

	boolean isEmpty() {
		return groups.isEmpty();
	}

	Stream<Row<?, ?>> rows() {
		return groups.stream().flatMap(List::stream);
	}

	/** @return the row below the mouse, or the focused one if the player uses the keyboard. null if there is none */
	Row<?, ?> pointedAt() {
		return pointedAt;
	}

	float scroll() {
		return scroll;
	}

	/** What is too far is cut off when the list is drawn the next time. */
	void setScroll(float scroll) {
		this.scroll = scroll;
		wantedScroll = scroll;
	}

	/** @param rows negative to go up */
	void scrollBy(float rows) {
		wantedScroll = Math.clamp(wantedScroll + rows * Row.HEIGHT, 0, maxScroll);
	}

	/** Glides after the wheel. */
	private void glide() {
		long now = System.nanoTime();
		float left = (wantedScroll - scroll) * (float) Math.exp(-(now - lastDrawn) / 1e9 / SCROLL_SECONDS);
		lastDrawn = now;
		scroll = Math.abs(left) < 1 ? wantedScroll : wantedScroll - left;
	}

	/** Scrolls just as far as it takes to see all of this row. */
	void reveal(Row<?, ?> row) {
		setScroll(scroll + Math.min(0, row.top - row.clipTop) + Math.max(0, row.top + row.height() - row.clipBottom));
	}

	/**
	 * The first four are the edges of the list.
	 *
	 * @param isByKeyboard whether the focus counts instead of the mouse
	 */
	void draw(Canvas canvas, float left, float top, float right, float bottom, double mouseX, double mouseY, boolean isByKeyboard) {
		maxScroll = Math.max(0, contentHeight() - (bottom - top));
		wantedScroll = Math.clamp(wantedScroll, 0, maxScroll);
		glide();
		scroll = Math.clamp(scroll, 0, maxScroll);
		float rowLeft = left + SettingsScreen.MARGIN;
		float rowRight = right - SettingsScreen.MARGIN;
		// By whole pixels, otherwise boxes and letters are rounded differently and jump against each other
		placeRows(rowLeft, top, rowRight, bottom, Math.round(scroll * canvas.unit) / canvas.unit);
		pointedAt = findPointedAt(Canvas.toGui(mouseX), Canvas.toGui(mouseY), isByKeyboard);
		canvas.clip(left + 1, top, right - left - 2, bottom - top, () -> {
			for (var group : groups) {
				for (var row : group) {
					if (row.top < bottom && row.top + row.height() > top) {
						row.draw(canvas, mouseX, mouseY);
						if (row != group.getLast()) {
							canvas.box(rowLeft, row.top + row.height() - 1, rowRight - rowLeft, 1, 0, Palette.RAISED);
						}
					}
				}
			}
		});
		if (maxScroll > 0) {
			float track = bottom - top;
			float length = Math.max(MIN_SCROLLBAR_HEIGHT, track * track / (track + maxScroll));
			canvas.box(right - 10, top + (track - length) * scroll / maxScroll, SCROLLBAR_WIDTH, length, SCROLLBAR_WIDTH / 2, Palette.LINE);
		}
	}

	private float contentHeight() {
		float height = -GROUP_GAP;
		for (var group : groups) {
			height += GROUP_GAP;
			for (var row : group) {
				height += row.height();
			}
		}
		return height;
	}

	private void placeRows(float left, float top, float right, float bottom, float shift) {
		float y = top - shift;
		for (var group : groups) {
			for (var row : group) {
				row.place(left, y, right, top, bottom);
				y += row.height();
			}
			y += GROUP_GAP;
		}
	}

	private Row<?, ?> findPointedAt(double guiX, double guiY, boolean isByKeyboard) {
		for (var group : groups) {
			for (var row : group) {
				if (isByKeyboard ? row.isFocused() : row.isMouseOver(guiX, guiY)) {
					return row;
				}
			}
		}
		return null;
	}
}
