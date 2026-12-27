package de.raindancer118.damascium.engine;

import java.nio.IntBuffer;

/** What {@link QuadShapes} packed, as {@link Quads#corner} wrote it. The same steps as in terrain.vsh. */
final class Unpacked {
	private static final int PLACE = 0xFFFF;
	/** The largest corner of a box that says nothing. */
	static final int EVERYWHERE = (1 << 30) - 1;

	private Unpacked() {}

	static IntBuffer quads(Mesh mesh, QuadShapes shapes) {
		int[] packed = new int[mesh.total * QuadShapes.INTS];
		mesh.quads.asIntBuffer().get(0, packed);
		return IntBuffer.wrap(quads(packed, shapes));
	}

	static int[] quads(int[] packed, QuadShapes shapes) {
		int count = shapes.shapes();
		int[] known = new int[count * Quads.INTS];
		shapes.copyShapes(0, count, (numbers, first, length, at) -> System.arraycopy(numbers, first, known, at, length));
		int[] colors = new int[shapes.colors()];
		shapes.copyColors(0, colors.length, (numbers, first, length, at) -> System.arraycopy(numbers, first, colors, at, length));
		int[] quads = new int[packed.length / QuadShapes.INTS * Quads.INTS];
		for (int i = 0; i < packed.length / QuadShapes.INTS; i++) {
			int rest = packed.length / QuadShapes.INTS + 3 * i;
			int[] quad = {packed[i], packed[rest], packed[rest + 1], packed[rest + 2]};
			boolean isFine = quad[0] < 0;
			int color = isFine ? 0 : quad[3] >>> 16;
			int shape = color == QuadShapes.WHOLE ? quad[1] : quad[0] >>> 12 & QuadShapes.MOST;
			for (int corner = 0; corner < 4; corner++) {
				int to = i * Quads.INTS + corner * Quads.CORNER_INTS;
				System.arraycopy(known, shape * Quads.INTS + corner * Quads.CORNER_INTS, quads, to, Quads.CORNER_INTS);
				quads[to] = quads[to] + ((quad[0] & 15) << 11) & PLACE | (quads[to] >>> 16) + ((quad[0] >> 4 & 15) << 11) << 16;
				quads[to + 1] = quads[to + 1] + ((quad[0] >> 8 & 15) << 11) & PLACE | quads[to + 1] & ~PLACE;
				if (color != QuadShapes.WHOLE) {
					int light = isFine ? 0
							: corner < 2 ? quad[2] >>> 12 * corner : corner == 2 ? quad[3] : quad[2] >>> 24 | (quad[3] >> 12 & 15) << 8;
					quads[to + 1] |= (light & 63) << 18 | (light >> 6 & 63) << 26
							| (isFine ? quad[2 + (corner >> 1)] >>> 16 * (corner & 1) << 16 : 0);
					boolean isPair = quad[1] != 0 && quad[1] >>> 8 == 0;
					quads[to + 2] = !isPair ? colors[color] | (quad[1] >>> 8 * corner & 0xFF) << 24
							: corner == 0 ? colors[color] : corner == 1 ? quad[1] : 0;
				}
			}
		}
		return quads;
	}

	/** Two numbers per shape, as {@link ShapeMemory} has them. */
	static int[] boxes(QuadShapes shapes) {
		int[] boxes = new int[2 * shapes.shapes()];
		shapes.copyShapes(0, boxes.length / 2, (numbers, first, length, at) -> {
			for (int i = 0; i < length; i += Quads.INTS) {
				QuadShapes.box(numbers, first + i, boxes, (at + i) / Quads.INTS * 2);
			}
		});
		return boxes;
	}

	/** @return smallest and largest corner, null if there is nothing to see. The same steps as in pick.csh */
	static int[] box(int head, int[] boxes) {
		int shape = head >>> 12 & QuadShapes.MOST;
		if (shape == QuadShapes.MOST || boxes[2 * shape] < 0) {
			return new int[] {0, EVERYWHERE};
		}
		int low = 0;
		int high = 0;
		for (int axis = 0; axis < 3; axis++) {
			int moved = (head >> 4 * axis & 15) << 5;
			int from = (boxes[2 * shape] >> 10 * axis & 1023) + moved;
			int to = Math.min((boxes[2 * shape + 1] >> 10 * axis & 1023) + moved, 1023);
			if (from > to) {
				return null;
			}
			low |= from << 10 * axis;
			high |= to << 10 * axis;
		}
		return new int[] {low, high};
	}
}
