package de.raindancer118.damascium.looks;

import de.raindancer118.damascium.mixin.SpriteContentsAccessor;
import java.util.BitSet;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;

/** What a square texture shows, counted from its lower left corner. Of an animated one only the first picture. */
final class Texels {
	/** Finer ones would give each plant thousands of sides. */
	private static final int LARGEST = 32;
	private static final int HOLE = 128;
	/** How much more red than green is no longer a leaf or a stalk. */
	private static final float RED = 1.1F;
	/** The same for a plant without any green. Ripe wheat is yellow and stays flat, nether wart is really red. */
	private static final float ALL_RED = 1.5F;

	final int size;
	private final BitSet filled = new BitSet();
	private final BitSet red = new BitSet();
	private int deepRed;

	private Texels(int size) {
		this.size = size;
	}

	/** @return null if there are too many to make something solid of them */
	static Texels of(TextureAtlasSprite sprite) {
		int size = sprite.contents().width();
		if (size > LARGEST || size != sprite.contents().height()) {
			return null;
		}
		var image = ((SpriteContentsAccessor) sprite.contents()).damascium$image();
		int[] colors = new int[size * size];
		for (int i = 0; i < colors.length; i++) {
			colors[i] = image.getPixelRGBA(i % size, i / size);
		}
		return of(size, colors);
	}

	/** @param colors row by row from the top, red in the lowest bits */
	static Texels of(int size, int[] colors) {
		var texels = new Texels(size);
		for (int i = 0; i < colors.length; i++) {
			int color = colors[i];
			if (color >>> 24 >= HOLE) {
				int at = (size - 1 - i / size) * size + i % size;
				texels.filled.set(at);
				int green = color >> 8 & 255;
				texels.red.set(at, (color & 255) > RED * green);
				texels.deepRed += (color & 255) > ALL_RED * green ? 1 : 0;
			}
		}
		return texels;
	}

	boolean isFilled(int x, int y) {
		return isInside(x, y) && filled.get(y * size + x);
	}

	/** @return whether it has the color of a root, wherever it is */
	boolean isRoot(int x, int y) {
		return isInside(x, y) && red.get(y * size + x);
	}

	private boolean isInside(int x, int y) {
		return x >= 0 && y >= 0 && x < size && y < size;
	}

	/**
	 * Roots have another color than the leaves above them. Where nothing is green, like on nether wart, they are all there is.
	 * @return how many rows from the ground up show roots, 0 for a plant that has none to be seen
	 */
	int rootRows() {
		if (2 * red.cardinality() > filled.cardinality()) {
			return red.equals(filled) && 2 * deepRed > filled.cardinality() ? size : 0;
		}
		int rows = 0;
		while (rows < size && 2 * count(red, rows) > count(filled, rows)) {
			rows++;
		}
		return rows;
	}

	private int count(BitSet kind, int row) {
		return kind.get(row * size, (row + 1) * size).cardinality();
	}
}
