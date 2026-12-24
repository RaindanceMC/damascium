package de.raindancer118.damascium.engine;

import java.util.ArrayList;
import java.util.List;
import org.joml.Vector4f;

/**
 * Rectangles that hold everything visible in a picture that is mostly empty, like the one of rain. See docs/PROOF.md, lemma 35.
 *
 * @param streaks left, top, right and bottom as parts of the picture, as many as the shader has room for
 */
record TextureStreaks(Vector4f[] streaks, int count) {
	static final int MOST = 64;
	/** Finer than this nobody has to look. */
	private static final int COLUMNS = 64;
	private static final int ROWS = 256;
	/** More of the picture than that, and drawing all of it at once is not slower. */
	private static final double MOST_AREA = 0.3;
	/** One more rectangle takes about as long as so many cells. */
	private static final int PRICE = 16;
	private static final float MARGIN = 1 / 16F;

	private record Box(int left, int top, int right, int bottom) {
		int area() {
			return (right - left) * (bottom - top);
		}

		boolean touches(Box other) {
			return left <= other.right && other.left <= right && top <= other.bottom && other.top <= bottom;
		}

		Box with(Box other) {
			return new Box(Math.min(left, other.left), Math.min(top, other.top), Math.max(right, other.right),
					Math.max(bottom, other.bottom));
		}
	}

	/**
	 * @param visible row by row.
	 * @return null if there is too much to see in it
	 */
	static TextureStreaks of(boolean[] visible, int width, int height) {
		int cellWidth = Math.max(1, width / COLUMNS);
		int cellHeight = Math.max(1, height / ROWS);
		int columns = (width + cellWidth - 1) / cellWidth;
		int rows = (height + cellHeight - 1) / cellHeight;
		var cells = new boolean[columns * rows];
		for (int i = 0; i < visible.length; i++) {
			cells[i / width / cellHeight * columns + i % width / cellWidth] |= visible[i];
		}
		var boxes = uninterrupted(cells, columns, rows);
		if (boxes.size() > 8 * MOST) {
			return null;
		}
		for (int price = PRICE;; price *= 2) {
			join(boxes, price);
			if (boxes.stream().mapToInt(Box::area).sum() > MOST_AREA * columns * rows) {
				return null;
			}
			if (boxes.size() <= MOST) {
				break;
			}
		}
		var streaks = new Vector4f[MOST];
		for (int i = 0; i < MOST; i++) {
			streaks[i] = i < boxes.size() ? scaled(boxes.get(i), cellWidth, cellHeight, width, height) : new Vector4f();
		}
		return new TextureStreaks(streaks, boxes.size());
	}

	/** @return the parts of each column that have no gap, from top to bottom and from left to right */
	private static List<Box> uninterrupted(boolean[] cells, int columns, int rows) {
		var boxes = new ArrayList<Box>();
		for (int row = 0; row < rows; row++) {
			for (int column = 0; column < columns; column++) {
				boolean isStart = cells[row * columns + column] && (row == 0 || !cells[(row - 1) * columns + column]);
				if (!isStart) {
					continue;
				}
				int end = row + 1;
				while (end < rows && cells[end * columns + column]) {
					end++;
				}
				boxes.add(new Box(column, row, column + 1, end));
			}
		}
		return boxes;
	}

	/** Those that touch have to become one, the others only if that is cheaper. */
	private static void join(List<Box> boxes, int price) {
		for (int i = 0; i < boxes.size(); i++) {
			for (int j = 0; j < boxes.size(); j++) {
				var one = boxes.get(i);
				var other = boxes.get(j);
				var both = one.with(other);
				if (i != j && (one.touches(other) || both.area() < one.area() + other.area() + price)) {
					boxes.set(i, both);
					boxes.remove(j);
					// Whatever did not fit before may fit now
					i = -1;
					break;
				}
			}
		}
	}

	private static Vector4f scaled(Box box, int cellWidth, int cellHeight, int width, int height) {
		return new Vector4f(box.left == 0 ? 0 : (box.left * cellWidth - MARGIN) / width,
				box.top == 0 ? 0 : (box.top * cellHeight - MARGIN) / height, Math.min(1, (box.right * cellWidth + MARGIN) / width),
				Math.min(1, (box.bottom * cellHeight + MARGIN) / height));
	}
}
