package de.raindancer118.damascium.ground;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import net.minecraft.world.level.biome.Climate;

/**
 * All biomes of a dimension, grouped into layers with the same range of depths. Within a column, one search per layer answers for every
 * height, where Minecraft searches a list of 7593 entries for each of them. Theorem 5 of docs/proof/ground.md.
 */
public final class BiomeLayers<T> {
	/** Climate values up to here cannot make a sum of squares overflow. */
	private static final int MAX_CLIMATE = 1 << 28;
	private static final int MAX_LAYERS = 64;
	/** Where the depth stands among the seven climate values, and where the others do. */
	private static final int DEPTH_INDEX = 4;
	private static final int[] OTHER_INDICES = {0, 1, 2, 3, 5, 6};
	/** The lowest and the highest of each of the other values. */
	private static final int BOX_SIZE = 2 * OTHER_INDICES.length;

	/**
	 * What is left of Minecraft's tree for one layer, node by node in the order in which Minecraft goes through it.
	 *
	 * @param boxes {@link #BOX_SIZE} numbers for each node
	 * @param next where the search goes on after a node that is too far away
	 * @param leaf the index of the leaf, or -1 for a branch
	 */
	private record LayerTree(short[] boxes, int[] next, int[] leaf) {}

	/** Collects the nodes of a {@link LayerTree} in the order in which the search visits them. */
	private static final class LayerTreeBuilder {
		private final List<Climate.Parameter[]> boxes = new ArrayList<>();
		private final List<Integer> next = new ArrayList<>();
		private final List<Integer> leaf = new ArrayList<>();

		/** Goes through a part of Minecraft's tree and leaves out branches without a leaf in this layer. */
		private <T> int addNodes(Climate.RTree.Node<T> node, Climate.Parameter depth, int firstLeaf) {
			if (node instanceof Climate.RTree.Leaf<T>) {
				if (node.parameterSpace[DEPTH_INDEX].equals(depth)) {
					boxes.add(node.parameterSpace);
					leaf.add(firstLeaf);
					next.add(next.size() + 1);
				}
				return firstLeaf + 1;
			}
			int index = next.size();
			boxes.add(node.parameterSpace);
			leaf.add(-1);
			next.add(0);
			int nextLeaf = firstLeaf;
			for (var child : ((Climate.RTree.SubTree<T>) node).children) {
				nextLeaf = addNodes(child, depth, nextLeaf);
			}
			if (next.size() == index + 1) {
				boxes.removeLast();
				leaf.removeLast();
				next.removeLast();
			} else {
				next.set(index, next.size());
			}
			return nextLeaf;
		}

		private LayerTree build() {
			var flat = new short[boxes.size() * BOX_SIZE];
			for (int i = 0; i < flat.length; i++) {
				var range = boxes.get(i / BOX_SIZE)[OTHER_INDICES[i % BOX_SIZE / 2]];
				flat[i] = (short) (i % 2 == 0 ? range.min() : range.max());
			}
			return new LayerTree(flat, next.stream().mapToInt(i -> i).toArray(), leaf.stream().mapToInt(i -> i).toArray());
		}
	}

	private final Climate.RTree<T> tree;
	private final Climate.RTree.Leaf<T>[] leaves;
	/** By layer. */
	private final int[] minDepths;
	private final int[] maxDepths;
	private final LayerTree[] trees;

	@SuppressWarnings("unchecked")
	private BiomeLayers(Climate.RTree<T> tree) {
		this.tree = tree;
		leaves = leaves(tree.root).toArray(Climate.RTree.Leaf[]::new);
		var builders = new LinkedHashMap<Climate.Parameter, LayerTreeBuilder>();
		for (var leaf : leaves) {
			builders.computeIfAbsent(leaf.parameterSpace[DEPTH_INDEX], depth -> new LayerTreeBuilder());
		}
		minDepths = builders.keySet().stream().mapToInt(depth -> (int) depth.min()).toArray();
		maxDepths = builders.keySet().stream().mapToInt(depth -> (int) depth.max()).toArray();
		builders.forEach((depth, builder) -> builder.addNodes(tree.root, depth, 0));
		trees = builders.values().stream().map(LayerTreeBuilder::build).toArray(LayerTree[]::new);
	}

	/** @return whether the numbers of the tree fit */
	public static boolean isPossible(Climate.RTree<?> tree) {
		return Arrays.stream(tree.root.parameterSpace).allMatch(range -> range.min() >= Short.MIN_VALUE && range.max() <= Short.MAX_VALUE)
				&& leaves(tree.root).stream().map(leaf -> leaf.parameterSpace[DEPTH_INDEX]).distinct().count() <= MAX_LAYERS;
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

	Climate.RTree<T> tree() {
		return tree;
	}

	int layerCount() {
		return trees.length;
	}

	/** The search in the columns of one chunk. */
	static final class Search<T> {
		private final BiomeLayers<T> layers;
		private final int layerCount;
		/** By column. */
		private final long[][] climates;
		private final boolean[] isOutOfRange;
		/** By column and layer: the smallest distance without the depth, and the first leaf that has it. */
		private final long[] distances;
		private final int[] nearestLeaves;
		/** The result of the last search. */
		Climate.RTree.Leaf<T> last;

		/**
		 * @param climates the seven climate values of each column in Minecraft's order. The depth is filled in later
		 * @param last what the tree gave the last time in this thread, or null
		 */
		Search(BiomeLayers<T> layers, long[][] climates, Climate.RTree.Leaf<T> last) {
			this.layers = layers;
			this.climates = climates;
			this.last = last;
			layerCount = layers.trees.length;
			isOutOfRange = new boolean[climates.length];
			distances = new long[climates.length * layerCount];
			nearestLeaves = new int[climates.length * layerCount];
			for (int column = 0; column < climates.length; column++) {
				for (int index : OTHER_INDICES) {
					isOutOfRange[column] |= isOutOfRange(climates[column][index]);
				}
				for (int layer = 0; !isOutOfRange[column] && layer < layerCount; layer++) {
					searchLayer(climates[column], layers.trees[layer], column * layerCount + layer);
				}
			}
		}

		private static boolean isOutOfRange(long value) {
			return value < -MAX_CLIMATE || value > MAX_CLIMATE;
		}

		private void searchLayer(long[] climate, LayerTree tree, int resultIndex) {
			var boxes = tree.boxes;
			var next = tree.next;
			int temperature = (int) climate[0];
			int humidity = (int) climate[1];
			int continentalness = (int) climate[2];
			int erosion = (int) climate[3];
			int weirdness = (int) climate[5];
			long least = Long.MAX_VALUE;
			int node = 0;
			while (node < next.length) {
				int box = node * BOX_SIZE;
				long distance = squaredDistance(boxes, box, temperature) + squaredDistance(boxes, box + 2, humidity)
						+ squaredDistance(boxes, box + 4, continentalness) + squaredDistance(boxes, box + 6, erosion)
						+ squaredDistance(boxes, box + 8, weirdness) + squaredDistance(boxes, box + 10, 0);
				if (distance >= least) {
					node = next[node];
					continue;
				}
				if (tree.leaf[node] >= 0) {
					least = distance;
					nearestLeaves[resultIndex] = tree.leaf[node];
				}
				node++;
			}
			distances[resultIndex] = least;
		}

		/** @param index of the lowest value of a range, with the highest one behind it */
		private static long squaredDistance(short[] boxes, int index, int value) {
			long distance = Math.max(0, Math.max(boxes[index] - value, value - boxes[index + 1]));
			return distance * distance;
		}

		/** @return the same leaf as Minecraft's search, if it began with {@link #last} */
		Climate.RTree.Leaf<T> find(int column, long depth) {
			var climate = climates[column];
			climate[DEPTH_INDEX] = depth;
			if (isOutOfRange[column] || isOutOfRange(depth)) {
				last = layers.tree.root.search(climate, last, Climate.RTree.Node::distance);
				return last;
			}
			long least = Long.MAX_VALUE;
			int nearest = 0;
			for (int layer = 0, i = column * layerCount; layer < layerCount; layer++, i++) {
				long depthDistance = Math.max(0, Math.max(layers.minDepths[layer] - depth, depth - layers.maxDepths[layer]));
				long distance = distances[i] + depthDistance * depthDistance;
				if (distance < least || distance == least && nearestLeaves[i] < nearest) {
					least = distance;
					nearest = nearestLeaves[i];
				}
			}
			var leaf = layers.leaves[nearest];
			if (leaf != last && (last == null || last.distance(climate) > least)) {
				last = leaf;
			}
			return last;
		}
	}
}
