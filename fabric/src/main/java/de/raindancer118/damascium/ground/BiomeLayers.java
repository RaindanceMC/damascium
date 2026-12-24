package de.raindancer118.damascium.ground;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import net.minecraft.world.level.biome.Climate;

/**
 * All biomes of a dimension by the range of depths they lie in. Within a column, one search per layer answers for every height.
 * docs/proof/ground.md, theorem 5.
 */
public final class BiomeLayers<T> {
	/** Climate values up to here cannot make a sum of squares overflow. */
	private static final int LIMIT = 1 << 28;
	private static final int MOST = 64;
	private static final int DEPTH = 4;
	private static final int[] OTHERS = {0, 1, 2, 3, 5, 6};
	private static final int BOX = 2 * OTHERS.length;

	private final Climate.RTree<T> tree;
	private final Climate.RTree.Leaf<T>[] leaves;
	private final int[] from;
	private final int[] to;
	private final Branches[] branches;

	/**
	 * What is left of Minecraft's tree for one layer, in the order it goes through it.
	 *
	 * @param boxes lowest and highest value, for everything but the depth
	 * @param next where it goes on after a branch that is too far away
	 * @param leaf or -1
	 */
	private record Branches(short[] boxes, int[] next, int[] leaf) {}

	private static final class Growing {
		private final List<Climate.Parameter[]> boxes = new ArrayList<>();
		private final List<Integer> next = new ArrayList<>();
		private final List<Integer> leaf = new ArrayList<>();

		private Branches finish() {
			var flat = new short[boxes.size() * BOX];
			for (int i = 0; i < flat.length; i++) {
				var range = boxes.get(i / BOX)[OTHERS[i % BOX / 2]];
				flat[i] = (short) (i % 2 == 0 ? range.min() : range.max());
			}
			return new Branches(flat, next.stream().mapToInt(i -> i).toArray(), leaf.stream().mapToInt(i -> i).toArray());
		}
	}

	/** @return whether the numbers fit */
	public static boolean isPossible(Climate.RTree<?> tree) {
		return Arrays.stream(tree.root.parameterSpace).allMatch(range -> range.min() >= Short.MIN_VALUE && range.max() <= Short.MAX_VALUE)
				&& leaves(tree.root).stream().map(leaf -> leaf.parameterSpace[DEPTH]).distinct().count() <= MOST;
	}

	public static <T> BiomeLayers<T> of(Climate.RTree<T> tree) {
		return new BiomeLayers<>(tree);
	}

	private static <T> List<Climate.RTree.Leaf<T>> leaves(Climate.RTree.Node<T> node) {
		if (node instanceof Climate.RTree.Leaf<T> leaf) {
			return List.of(leaf);
		}
		var all = new ArrayList<Climate.RTree.Leaf<T>>();
		for (var child : ((Climate.RTree.SubTree<T>) node).children) {
			all.addAll(leaves(child));
		}
		return all;
	}

	@SuppressWarnings("unchecked")
	private BiomeLayers(Climate.RTree<T> tree) {
		this.tree = tree;
		leaves = leaves(tree.root).toArray(Climate.RTree.Leaf[]::new);
		var layers = new LinkedHashMap<Climate.Parameter, Growing>();
		for (var leaf : leaves) {
			layers.computeIfAbsent(leaf.parameterSpace[DEPTH], depth -> new Growing());
		}
		from = layers.keySet().stream().mapToInt(depth -> (int) depth.min()).toArray();
		to = layers.keySet().stream().mapToInt(depth -> (int) depth.max()).toArray();
		layers.forEach((depth, growing) -> grow(tree.root, depth, growing, 0));
		branches = layers.values().stream().map(Growing::finish).toArray(Branches[]::new);
	}

	/** @return how many leaves there have been so far */
	private static <T> int grow(Climate.RTree.Node<T> node, Climate.Parameter depth, Growing layer, int leaves) {
		if (node instanceof Climate.RTree.Leaf<T>) {
			if (node.parameterSpace[DEPTH].equals(depth)) {
				layer.boxes.add(node.parameterSpace);
				layer.leaf.add(leaves);
				layer.next.add(layer.next.size() + 1);
			}
			return leaves + 1;
		}
		int at = layer.next.size();
		layer.boxes.add(node.parameterSpace);
		layer.leaf.add(-1);
		layer.next.add(0);
		for (var child : ((Climate.RTree.SubTree<T>) node).children) {
			leaves = grow(child, depth, layer, leaves);
		}
		if (layer.next.size() == at + 1) {
			layer.boxes.removeLast();
			layer.leaf.removeLast();
			layer.next.removeLast();
		} else {
			layer.next.set(at, layer.next.size());
		}
		return leaves;
	}

	Climate.RTree<T> tree() {
		return tree;
	}

	int count() {
		return branches.length;
	}

	/** The columns of one chunk. */
	static final class Search<T> {
		private final BiomeLayers<T> layers;
		private final int count;
		private final long[][] climates;
		private final boolean[] isStrange;
		/** The smallest distance without the depth, for each column and layer, and the first leaf that has it. */
		private final long[] distances;
		private final int[] nearest;
		Climate.RTree.Leaf<T> last;

		/**
		 * @param climates for each column, in Minecraft's order. The depth is filled in later
		 * @param last what the tree gave the last time in this thread, or null
		 */
		Search(BiomeLayers<T> layers, long[][] climates, Climate.RTree.Leaf<T> last) {
			this.layers = layers;
			this.climates = climates;
			this.last = last;
			count = layers.branches.length;
			isStrange = new boolean[climates.length];
			distances = new long[climates.length * count];
			nearest = new int[climates.length * count];
			for (int column = 0; column < climates.length; column++) {
				for (int other : OTHERS) {
					isStrange[column] |= isStrange(climates[column][other]);
				}
				for (int layer = 0; !isStrange[column] && layer < count; layer++) {
					find(climates[column], layer, column * count + layer);
				}
			}
		}

		private static boolean isStrange(long value) {
			return value < -LIMIT || value > LIMIT;
		}

		private void find(long[] climate, int layer, int result) {
			var branches = layers.branches[layer];
			var boxes = branches.boxes;
			var next = branches.next;
			int temperature = (int) climate[0];
			int humidity = (int) climate[1];
			int continentalness = (int) climate[2];
			int erosion = (int) climate[3];
			int weirdness = (int) climate[5];
			long least = Long.MAX_VALUE;
			int node = 0;
			while (node < next.length) {
				int box = node * BOX;
				long distance = square(boxes, box, temperature) + square(boxes, box + 2, humidity) + square(boxes, box + 4, continentalness)
						+ square(boxes, box + 6, erosion) + square(boxes, box + 8, weirdness) + square(boxes, box + 10, 0);
				if (distance >= least) {
					node = next[node];
					continue;
				}
				if (branches.leaf[node] >= 0) {
					least = distance;
					nearest[result] = branches.leaf[node];
				}
				node++;
			}
			distances[result] = least;
		}

		private static long square(short[] boxes, int at, int value) {
			long distance = Math.max(0, Math.max(boxes[at] - value, value - boxes[at + 1]));
			return distance * distance;
		}

		Climate.RTree.Leaf<T> find(int column, long depth) {
			var climate = climates[column];
			climate[DEPTH] = depth;
			if (isStrange[column] || isStrange(depth)) {
				return last = layers.tree.root.search(climate, last, Climate.RTree.Node::distance);
			}
			long least = Long.MAX_VALUE;
			int first = 0;
			for (int layer = 0, i = column * count; layer < count; layer++, i++) {
				long away = Math.max(0, Math.max(layers.from[layer] - depth, depth - layers.to[layer]));
				long distance = distances[i] + away * away;
				if (distance < least || distance == least && nearest[i] < first) {
					least = distance;
					first = nearest[i];
				}
			}
			var leaf = layers.leaves[first];
			if (leaf != last && (last == null || last.distance(climate) > least)) {
				last = leaf;
			}
			return last;
		}
	}
}
