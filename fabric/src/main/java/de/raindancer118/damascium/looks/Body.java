package de.raindancer118.damascium.looks;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.core.Direction;
import org.joml.Quaternionf;
import org.joml.Vector2f;
import org.joml.Vector3f;

/**
 * Something round that a texture shows from one side, like a carrot or the cap of nether wart. It is as deep as it is wide, all of it
 * around the same axis. From the top down it gets wider by one texel on each side per row at most, and never again below a cap: what is
 * beyond that belongs to others. No row is much narrower than the one below, or it would look like steps.
 *
 * @param middle of its upper end, in texels from the left
 * @param boxes from the ground up, one for all rows that are equally wide
 */
record Body(float middle, List<Box> boxes) {
	/** How much narrower a box is than the one below. */
	private static final int STEP = 1;

	/** @param left where its texture is, in texels like everything else */
	record Box(int left, int bottom, int right, int top, int width) {
		Box(int left, int bottom, int right, int top) {
			this(left, bottom, right, top, right - left);
		}

		private Box on(Box below) {
			return new Box(left, bottom, right, top, Math.max(width, below.width - STEP));
		}
	}

	/** @return every body that ends somewhere in the lowest rows of a texture, from left to right */
	static List<Body> of(Texels texels, int rows) {
		var ends = new ArrayList<Box>();
		for (int y = 0; y < rows; y++) {
			for (int left = 0; left < texels.size; left++) {
				if (!texels.isRoot(left, y)) {
					continue;
				}
				int right = left;
				boolean isEnd = true;
				for (; texels.isRoot(right, y); right++) {
					isEnd &= y + 1 == rows || !texels.isRoot(right, y + 1);
				}
				if (isEnd) {
					ends.add(new Box(left, y, right, y + 1));
				}
				left = right;
			}
		}
		ends.sort((a, b) -> a.left + a.right - b.left - b.right);
		var bodies = new ArrayList<Body>();
		for (int i = 0; i < ends.size(); i++) {
			var end = ends.get(i);
			int left = i == 0 ? 0 : between(ends.get(i - 1), end);
			int right = i == ends.size() - 1 ? texels.size : between(end, ends.get(i + 1));
			bodies.add(grow(texels, end, left, right));
		}
		return bodies;
	}

	private static int between(Box one, Box next) {
		return Math.round((one.left + one.right + next.left + next.right) / 4F);
	}

	private static Body grow(Texels texels, Box end, int mostLeft, int mostRight) {
		var boxes = new ArrayList<Box>();
		var above = end;
		boolean isStem = false;
		for (int y = end.bottom; y >= 0; y--) {
			int left = above.left;
			int right = above.right;
			while (left < right && !texels.isRoot(left, y)) {
				left++;
			}
			while (right > left && !texels.isRoot(right - 1, y)) {
				right--;
			}
			if (left == right) {
				break;
			}
			isStem |= right - left < above.width;
			if (!isStem && left > mostLeft && texels.isRoot(left - 1, y)) {
				left--;
			}
			if (!isStem && right < mostRight && texels.isRoot(right, y)) {
				right++;
			}
			if (!boxes.isEmpty() && left == above.left && right == above.right) {
				above = new Box(left, y, right, above.top);
				boxes.removeFirst();
			} else {
				above = new Box(left, y, right, y + 1);
			}
			boxes.addFirst(above);
		}
		for (int i = 1; i < boxes.size(); i++) {
			boxes.set(i, boxes.get(i).on(boxes.get(i - 1)));
		}
		return new Body((end.left + end.right) / 2F, List.copyOf(boxes));
	}

	int width() {
		return boxes.stream().mapToInt(Box::width).max().orElse(0);
	}

	/** @return how many texels would fill it */
	int size() {
		return boxes.stream().mapToInt(box -> box.width * box.width * (box.top - box.bottom)).sum();
	}

	/**
	 * @param at where its middle meets the ground, in texels
	 * @param scale of its width and its height
	 */
	void add(List<BakedQuad> quads, Texels texels, BakedQuad like, Vector3f at, Quaternionf turn, Vector2f scale) {
		var place = new Place(at, turn, scale);
		for (int i = 0; i < boxes.size(); i++) {
			var box = boxes.get(i);
			var builder = new Sides(quads, texels, like, box, place);
			builder.around();
			if (i == boxes.size() - 1 || boxes.get(i + 1).width < box.width) {
				builder.lid();
			}
			if (i > 0 && boxes.get(i - 1).width < box.width) {
				builder.floor();
			}
		}
	}

	private record Place(Vector3f at, Quaternionf turn, Vector2f scale) {
		/** @param x from the middle, like z */
		private Vector3f of(float x, float y, float z) {
			return turn.transform(new Vector3f(x * scale.x, y * scale.y, z * scale.x)).add(at);
		}
	}

	/** Those of one box. */
	private record Sides(List<BakedQuad> quads, Texels texels, BakedQuad like, Box box, Place place) {
		private void around() {
			var patch = patch(box.left, box.bottom, box.right, box.top);
			float a = -box.width / 2F;
			float b = -a;
			add(Direction.SOUTH, patch, at(a, box.top, b), at(a, box.bottom, b), at(b, box.bottom, b), at(b, box.top, b));
			add(Direction.NORTH, patch, at(b, box.top, a), at(b, box.bottom, a), at(a, box.bottom, a), at(a, box.top, a));
			add(Direction.EAST, patch, at(b, box.top, b), at(b, box.bottom, b), at(b, box.bottom, a), at(b, box.top, a));
			add(Direction.WEST, patch, at(a, box.top, a), at(a, box.bottom, a), at(a, box.bottom, b), at(a, box.top, b));
		}

		/** Looks from above like the uppermost part does from the side. */
		private void lid() {
			int depth = 1;
			while (depth < box.width && isFull(box.top - depth - 1)) {
				depth++;
			}
			float a = -box.width / 2F;
			float b = -a;
			add(Direction.UP, patch(box.left, box.top - depth, box.right, box.top), at(a, box.top, a), at(a, box.top, b), at(b, box.top, b),
					at(b, box.top, a));
		}

		private void floor() {
			float a = -box.width / 2F;
			float b = -a;
			add(Direction.DOWN, patch(box.left, box.bottom, box.right, box.bottom + 1), at(a, box.bottom, b), at(a, box.bottom, a),
					at(b, box.bottom, a), at(b, box.bottom, b));
		}

		private boolean isFull(int row) {
			for (int x = box.left; x < box.right; x++) {
				if (!texels.isRoot(x, row)) {
					return false;
				}
			}
			return true;
		}

		private Cards.Patch patch(float left, float bottom, float right, float top) {
			float size = texels.size;
			return new Cards.Patch(like.getSprite(), left / size, 1 - top / size, right / size, 1 - bottom / size);
		}

		private Vector3f at(float x, float y, float z) {
			return place.of(x, y, z).div(texels.size);
		}

		private void add(Direction side, Cards.Patch patch, Vector3f... corners) {
			var facing = place.turn.transform(side.step());
			quads.add(Cards.front(corners, patch, Cards.WHITE, like.getTintIndex(), Direction.getNearest(facing.x, facing.y, facing.z),
					true));
		}
	}
}
