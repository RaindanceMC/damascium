package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.vertex.VertexSorting;
import de.raindancer118.damascium.Given;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import net.minecraft.SharedConstants;
import net.minecraft.client.renderer.SectionBufferBuilderPack;
import net.minecraft.client.renderer.chunk.VisibilitySet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.SectionPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Builds sections of random blocks with Minecraft's own compiler and with ours. Every number of every corner has to be the same. */
class MesherTest {
	private static BlockModels fancy;
	private static BlockModels fast;
	private static List<Holder<Biome>> biomes;
	private static List<BlockState> all;

	@BeforeAll
	static void load() throws Exception {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		fancy = Looks.load(true);
		fast = new BlockModels(fancy.blocks(), fancy.fluids(), fancy.colors(), false);
		biomes = Place.biomes(new Random(5));
		all = new ArrayList<>();
		Block.BLOCK_STATE_REGISTRY.forEach(all::add);
	}

	/**
	 * One quad as the graphics card gets it, whoever made it.
	 * @param key what it could cover or be covered by if the order changed
	 */
	private record Seen(String key, String corners) {
		static Seen of(int layer, int[] quad) {
			int side = Quads.side(quad, 0);
			var center = new int[] {Quads.x(quad, 0) + Quads.x(quad, 8) >> 12, Quads.y(quad, 0) + Quads.y(quad, 8) >> 12,
				Quads.z(quad, 0) + Quads.z(quad, 8) >> 12};
			String place = layer == Layer.TRANSLUCENT ? ""
					: " side " + side + " block " + Arrays.toString(center)
							+ (side == Quads.ANY ? "" : " plane " + Quads.plane(quad, 0, side));
			return new Seen("layer " + layer + place, Arrays.stream(quad).mapToObj(Integer::toHexString).collect(Collectors.joining(" ")));
		}
	}

	private static Map<String, List<String>> sorted(List<Seen> quads) {
		var sorted = new TreeMap<String, List<String>>();
		quads.forEach(quad -> sorted.computeIfAbsent(quad.key, key -> new ArrayList<>()).add(quad.corners));
		// Those get sorted by their distance anyway
		sorted.computeIfPresent("layer " + Layer.TRANSLUCENT, (key, some) -> some.stream().sorted().toList());
		return sorted;
	}

	/** @param data the quads of the mesh as {@link Quads#corner} writes them */
	private static List<Seen> ours(Mesh mesh, IntBuffer data) {
		var quads = new ArrayList<Seen>();
		for (int group = 0; group < Mesh.GROUPS; group++) {
			for (int i = 0; i < mesh.counts[group]; i++) {
				int[] quad = new int[Quads.INTS];
				data.get(quad);
				// Packer leaves gaps
				if (Arrays.stream(quad).allMatch(number -> number == 0)) {
					continue;
				}
				int layer = group < Mesh.TRANSLUCENT ? group / Quads.SIDES : Layer.OPAQUE + group - Mesh.TRANSLUCENT;
				if (layer < Layer.OPAQUE) {
					assertEquals(group % Quads.SIDES, Quads.side(quad, 0));
				}
				for (int[] side : sides(quad, QuadPairs.kind(group))) {
					quads.add(Seen.of(layer, Theirs.shown(side)));
				}
			}
		}
		return quads;
	}

	/** Does what the shader does. */
	static List<int[]> sides(int[] quad, int kind) {
		if (kind == QuadPairs.NONE || !QuadPairs.isPair(quad, 0)) {
			return List.of(quad);
		}
		int[] front = quad.clone();
		int color = quad[2] | quad[6] << 24;
		for (int i = 0; i < 4; i++) {
			front[4 * i + 2] = color;
		}
		int[] back = front.clone();
		for (int i = 0; i < 4; i++) {
			int at = 4 * i;
			int other = 4 * QuadPairs.back(kind, i);
			back[at] = front[other];
			back[at + 1] = kind == QuadPairs.FLOWER ? front[at + 1] & 0xFFFF0000 | front[other + 1] & 0xFFFF : front[other + 1];
			back[at + 3] = front[kind == QuadPairs.FLOWER ? at + 3 : other + 3];
		}
		return List.of(front, back);
	}

	private static long sight(VisibilitySet set) {
		long sight = 0;
		for (var from : Direction.values()) {
			for (var to : Direction.values()) {
				if (set.visibilityBetween(from, to)) {
					sight |= 1L << from.ordinal() * 6 + to.ordinal();
				}
			}
		}
		return sight;
	}

	/** @return how many quads there were */
	private static int compare(Place place, int y, BlockModels models, boolean smooth, String what) {
		BlockTraits.forget(models);
		var region = new Region(place.level, new MeshStyle(models, smooth, place.blend, null), place.x, y, place.z, place.chunks,
				new byte[9],
				new SectionCopies());
		var mesh = new Mesher().build(region, place.x, y, place.z, Vec3.ZERO);
		var blocks = place.chunks[4].getSection(y - Place.LOWEST);
		try (var buffers = new SectionBufferBuilderPack()) {
			var results = Passes.compiler(smooth, models).compile(SectionPos.of(place.x, y, place.z), place.copy(y),
					VertexSorting.DISTANCE_TO_ORIGIN, buffers);
			Predicate<Integer> buried = index -> {
				int inside = Region.index(index & 15, index >> 8, index >> 4 & 15);
				// Commands can put water into full blocks, and it gets drawn even there
				return region.traits(inside).solid && !region.traits(inside).fluid && region.isBuried(inside);
			};
			var theirs = new ArrayList<Seen>();
			Theirs.quads(place, y, models, smooth, results, buried, (layer, quad) -> theirs.add(Seen.of(layer, quad)));
			var expected = sorted(theirs);
			var actual = sorted(ours(mesh, mesh.quads == null ? null : Unpacked.quads(mesh, region.style.shapes())));
			for (var part : expected.entrySet()) {
				if (part.getValue().size() > QuadPacker.MOST) {
					assertEquals(QuadPacker.MOST, actual.get(part.getKey()).size());
					continue;
				}
				assertEquals(part.getValue(), actual.get(part.getKey()),
						() -> what + ", " + part.getKey() + ", blocks " + around(part.getKey(), blocks.getStates()::get));
			}
			for (var key : actual.keySet()) {
				assertTrue(expected.containsKey(key),
						() -> what + ", only ours: " + key + ", blocks " + around(key, blocks.getStates()::get));
			}
			assertEquals(new HashSet<>(results.blockEntities), new HashSet<>(List.of(mesh.blockEntities)), what);
			assertEquals(sight(results.visibilitySet), mesh.sight, what);
			results.release();
			return expected.values().stream().mapToInt(List::size).sum();
		} finally {
			mesh.free();
		}
	}

	private interface Blocks3 {
		BlockState get(int x, int y, int z);
	}

	/** @return the blocks a quad may come from. Its place counts from 8 blocks before the section */
	private static String around(String key, Blocks3 blocks) {
		var numbers = key.replaceAll(".*\\[(.*)].*", "$1").split(", ");
		if (numbers.length != 3) {
			return "?";
		}
		int[] at = Arrays.stream(numbers).mapToInt(number -> Integer.parseInt(number) - 8).toArray();
		return Arrays.stream(at).anyMatch(number -> number < 0 || number > 15) ? "outside" : blocks.get(at[0], at[1], at[2]).toString();
	}

	private static List<BlockState> some(Random random, List<BlockState> from, int count) {
		return IntStream.range(0, count).mapToObj(i -> from.get(random.nextInt(from.size()))).toList();
	}

	@Test
	void theModelsAreThere() {
		int random = 0;
		int unknown = 0;
		BlockTraits.forget(fancy);
		for (var state : all) {
			if (state.getRenderShape() != RenderShape.MODEL) {
				continue;
			}
			assertFalse(Loaded.isMissing(fancy, state), state::toString);
			var faces = BlockTraits.of(state).faces();
			random += faces.isRandom() ? 1 : 0;
			unknown += faces == StateQuads.UNKNOWN ? 1 : 0;
		}
		assertEquals(0, unknown);
		assertTrue(random > 100);
	}

	/** Otherwise the tests would not notice what happens to {@link QuadPairs}. */
	@Test
	void bothSidesOfAPlaneAreOneQuad() {
		for (var block : List.of(Blocks.POPPY, Blocks.SHORT_GRASS, Blocks.WATER)) {
			var place = new Place(new Random(3), List.of(block.defaultBlockState()), 0, biomes);
			BlockTraits.forget(fancy);
			int y = Place.LOWEST + 1;
			var region = new Region(place.level, new MeshStyle(fancy, true, 0, null), place.x, y, place.z, place.chunks, new byte[9],
					new SectionCopies());
			var mesh = new Mesher().build(region, place.x, y, place.z, Vec3.ZERO);
			var data = Unpacked.quads(mesh, region.style.shapes());
			int pairs = 0;
			for (int group = 0; group < Mesh.GROUPS; group++) {
				for (int i = 0; i < mesh.counts[group]; i++) {
					int[] quad = new int[Quads.INTS];
					data.get(quad);
					pairs += QuadPairs.kind(group) != QuadPairs.NONE && QuadPairs.isPair(quad, 0) ? 1 : 0;
				}
			}
			mesh.free();
			assertTrue(pairs > 0, block::toString);
		}
	}

	/** What the player wants to be left out far away goes, and the section still knows that it was there. */
	@Test
	void grassCanBeLeftOut() {
		for (var block : List.of(Blocks.SHORT_GRASS, Blocks.TALL_GRASS, Blocks.POPPY)) {
			var place = new Place(new Random(3), List.of(block.defaultBlockState()), 0, biomes);
			BlockTraits.forget(fancy);
			int y = Place.LOWEST + 1;
			var far = new byte[9];
			Arrays.fill(far, Region.BARE);
			var region = new Region(place.level, new MeshStyle(fancy, true, 0, null), place.x, y, place.z, place.chunks, far,
					new SectionCopies());
			var mesh = new Mesher().build(region, place.x, y, place.z, Vec3.ZERO);
			boolean isGrass = block != Blocks.POPPY;
			assertEquals(isGrass, mesh.total == 0, block::toString);
			assertEquals(isGrass, mesh.grass, block::toString);
			mesh.free();
		}
	}

	@Test
	void anyBlocksBesideEachOther() {
		var random = new Random(1);
		int quads = 0;
		for (int round = 0; round < 40; round++) {
			var place = new Place(random, some(random, all, 1 << random.nextInt(13)), random.nextDouble(), biomes);
			int y = Place.LOWEST + random.nextInt(Place.SECTIONS);
			quads += compare(place, y, random.nextBoolean() ? fancy : fast, random.nextInt(4) > 0, "round " + round);
		}
		assertTrue(quads > 100_000, "only " + quads);
	}

	/** Most of a real world: full blocks and what grows and flows between them. */
	@Test
	void landscapes() {
		var random = new Random(2);
		var usual = new ArrayList<BlockState>();
		for (var block : List.of(Blocks.STONE, Blocks.DIRT, Blocks.GRASS_BLOCK, Blocks.SAND, Blocks.GRAVEL, Blocks.NETHERRACK,
				Blocks.GLOWSTONE, Blocks.MAGMA_BLOCK)) {
			usual.addAll(IntStream.range(0, 6).mapToObj(i -> block.defaultBlockState()).toList());
		}
		for (var block : List.of(Blocks.WATER, Blocks.LAVA, Blocks.OAK_LEAVES, Blocks.SHORT_GRASS, Blocks.TALL_GRASS, Blocks.POPPY,
				Blocks.GLASS, Given.redGlass(), Blocks.ICE,
				Blocks.OAK_STAIRS, Blocks.STONE_SLAB, Blocks.OAK_FENCE, Blocks.REDSTONE_WIRE, Blocks.BAMBOO, Blocks.SNOW, Blocks.VINE,
				Blocks.KELP_PLANT, Blocks.SEAGRASS, Blocks.TORCH)) {
			usual.addAll(some(random, block.getStateDefinition().getPossibleStates(), 4));
		}
		int quads = 0;
		for (int round = 0; round < 40; round++) {
			var place = new Place(random, some(random, usual, 1 + random.nextInt(40)), 0.6 + 0.4 * random.nextDouble(), biomes);
			int y = Place.LOWEST + random.nextInt(Place.SECTIONS);
			quads += compare(place, y, random.nextBoolean() ? fancy : fast, random.nextInt(4) > 0, "round " + round);
		}
		assertTrue(quads > 100_000, "only " + quads);
	}

	/** Nothing hides any quads there. */
	@Test
	void everyStateAlone() {
		var random = new Random(3);
		int found = 0;
		for (int start = 0; start < all.size(); start += 512) {
			var some = all.subList(start, Math.min(start + 512, all.size()));
			var place = new Place(random, some, 0, biomes);
			found += compare(place, Place.LOWEST + 1 + random.nextInt(2), fancy, true, "states from " + start);
		}
		assertTrue(found > 100_000, "only " + found);
	}

	/** Some blocks of mods can only be drawn by Minecraft's own builder. What comes from there has to be the same as if we had done it. */
	@Test
	void minecraftsOwnBuilderMakesTheSame() {
		var random = new Random(6);
		int quads = 0;
		for (int round = 0; round < 10; round++) {
			var place = new Place(random, some(random, all, 200), random.nextDouble(), biomes);
			int y = Place.LOWEST + 1;
			BlockTraits.forget(fancy);
			var region = new Region(place.level, new MeshStyle(fancy, true, place.blend, null), place.x, y, place.z, place.chunks,
					new byte[9],
					new SectionCopies());
			region.open(new Region.Cache());
			var ours = new MeshSink();
			var theirs = new MeshSink();
			var own = new BlockMesher(ours);
			var usual = new BlockOutput(theirs);
			var oneOfOurs = new MeshSink();
			var oneOfTheirs = new MeshSink();
			var single = new BlockMesher(oneOfOurs);
			var usualSingle = new BlockOutput(oneOfTheirs);
			var different = new TreeSet<String>();
			var pos = new BlockPos.MutableBlockPos();
			for (int block = 0; block < 4096; block++) {
				int blockX = block & 15;
				int blockY = block >> 8;
				int blockZ = block >> 4 & 15;
				int index = Region.index(blockX, blockY, blockZ);
				var traits = region.traits(index);
				// Ours never gets those that draw themselves
				if (traits.model != null && !traits.drawsItself) {
					pos.set((place.x << 4) + blockX, (y << 4) + blockY, (place.z << 4) + blockZ);
					own.build(region, traits, pos, index, blockX, blockY, blockZ);
					usual.block(region, traits, pos, blockX, blockY, blockZ);
					single.build(region, traits, pos, index, blockX, blockY, blockZ);
					usualSingle.block(region, traits, pos, blockX, blockY, blockZ);
					if (!quads(oneOfOurs).equals(quads(oneOfTheirs))) {
						different.add(traits.state.toString());
					}
				}
			}
			var expected = quads(ours);
			assertEquals(Set.of(), different, "round " + round);
			assertEquals(expected, quads(theirs), "round " + round);
			quads += expected.values().stream().mapToInt(List::size).sum();
		}
		assertTrue(quads > 10_000, "only " + quads);
	}

	private static Map<String, List<String>> quads(MeshSink sink) {
		var mesh = new Mesh();
		sink.finish(mesh, 0, 0, 0);
		try {
			return sorted(ours(mesh, mesh.quads == null ? null : mesh.quads.asIntBuffer()));
		} finally {
			mesh.free();
		}
	}

	@Test
	void nothingAtAll() {
		var place = new Place(new Random(4), List.of(Blocks.AIR.defaultBlockState()), 1, biomes);
		assertEquals(0, compare(place, 0, fancy, true, "air"));
		assertFalse(place.chunks[4].isEmpty());
	}
}
