package de.raindancer118.damascium.ground;

import it.unimi.dsi.fastutil.objects.ObjectLists;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.levelgen.Beardifier;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseChunk;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.SurfaceRules;
import net.minecraft.world.level.levelgen.WorldGenerationContext;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.structure.pools.JigsawJunction;

/**
 * What the rules of a world put on its stone in some biome, without making any of it. They also know the biomes of data packs and other
 * mods. For several threads at once.
 */
public final class GuessedSurface {
	/**
	 * @param top what the ground is covered with
	 * @param soil what is right below that, also under shallow water
	 * @param rock what comes to light where it is steep
	 * @param bed what is under deep water
	 */
	public record Cover(BlockState top, BlockState soil, BlockState rock, BlockState bed) {}

	/** Counts what was found at several places. */
	private static final class Votes {
		private final Map<BlockState, Integer> counts = new HashMap<>();

		void add(BlockState state) {
			counts.merge(state, 1, Integer::sum);
		}

		BlockState winner() {
			return Collections.max(counts.entrySet(), Map.Entry.comparingByValue()).getKey();
		}
	}

	/** Down to so many blocks below the water the ground is like on land, only without grass. */
	public static final int SHALLOW = 8;

	/** Some rules follow a noise with waves of 64 blocks, so the chunks to look at are farther apart than that. */
	private static final int APART = 5;
	private static final int[] COLUMNS = {3, 12};

	private static final int SOIL_DEPTH = 3;
	private static final int ROCK_DEPTH = 12;
	private static final int WATER_DEPTH = 10;
	/** Instead of the height of the water above a block, if there is none. The rules know this value. */
	private static final int NO_WATER = Integer.MIN_VALUE;
	/** So much stone is below each block. */
	private static final int THICK = 64;

	private final NoiseBasedChunkGenerator generator;
	private final NoiseGeneratorSettings settings;
	private final RandomState random;
	private final LevelHeightAccessor world;
	private final Registry<Biome> biomes;

	public GuessedSurface(NoiseBasedChunkGenerator generator, RandomState random, LevelHeightAccessor world, Registry<Biome> biomes) {
		this.generator = generator;
		this.random = random;
		this.world = world;
		this.biomes = biomes;
		settings = generator.generatorSettings().value();
	}

	/** @return what is there most often around this place, if all of it were in this biome */
	public Cover of(Holder<Biome> biome, GuessedLand land, int blockX, int blockZ) {
		var top = new Votes();
		var soil = new Votes();
		var rock = new Votes();
		var bed = new Votes();
		int usual = land.height(blockX, blockZ);
		for (int i = 0; i < 4; i++) {
			var ground = new Ground(biome, new ChunkPos((blockX >> 4) + i % 2 * APART, (blockZ >> 4) + i / 2 * APART));
			for (int column = 0; column < 4; column++) {
				int x = ground.chunk.getPos().getBlockX(COLUMNS[column % 2]);
				int z = ground.chunk.getPos().getBlockZ(COLUMNS[column / 2]);
				int height = land.height(x, z);
				if (land.biome(x, height, z) != biome) {
					// Some rules ask how high the ground is
					height = usual;
				}
				ground.context.updateXZ(x, z);
				// Below that the rules are silent
				int lowest = ground.context.getMinSurfaceLevel();
				int dry = Math.max(height, Math.max(settings.seaLevel() + 1, lowest + ROCK_DEPTH));
				top.add(ground.at(x, dry, z, 1, NO_WATER));
				soil.add(ground.at(x, dry, z, SOIL_DEPTH, NO_WATER));
				rock.add(ground.at(x, dry, z, ROCK_DEPTH, NO_WATER));
				int wet = Math.max(Math.min(height, settings.seaLevel() - WATER_DEPTH), lowest + 1);
				bed.add(ground.at(x, wet, z, 1, wet + WATER_DEPTH));
			}
		}
		return new Cover(top.winner(), soil.winner(), rock.winner(), bed.winner());
	}

	/** The rules for one chunk that nobody makes. */
	private final class Ground {
		final ProtoChunk chunk;
		final SurfaceRules.Context context;
		private final SurfaceRules.SurfaceRule rule;

		Ground(Holder<Biome> biome, ChunkPos place) {
			chunk = new ProtoChunk(place, UpgradeData.EMPTY, world, biomes, null);
			var water = new Aquifer.FluidStatus(settings.seaLevel(), settings.defaultFluid());
			var nothing = new Beardifier(ObjectLists.<Beardifier.Rigid>emptyList().iterator(),
					ObjectLists.<JigsawJunction>emptyList().iterator());
			var noise = NoiseChunk.forChunk(chunk, random, nothing, settings, (x, y, z) -> water, Blender.empty());
			context = new SurfaceRules.Context(random.surfaceSystem(), random, chunk, noise, pos -> biome, biomes,
					new WorldGenerationContext(generator, world));
			rule = settings.surfaceRule().apply(context);
		}

		/** @param height of the ground there */
		BlockState at(int x, int height, int z, int depth, int water) {
			context.updateY(depth, THICK, water, x, height - depth, z);
			var state = rule.tryApply(x, height - depth, z);
			return state == null ? settings.defaultBlock() : state;
		}
	}
}
