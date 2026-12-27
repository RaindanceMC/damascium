package de.raindancer118.damascium.world;

import java.util.List;
import java.util.Random;
import java.util.stream.StreamSupport;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.Strategy;
import net.minecraft.world.level.chunk.UpgradeData;

/** Random chunks without a world around them. */
final class Chunks {
	static final LevelHeightAccessor HEIGHT = LevelHeightAccessor.create(-32, 96);
	static final List<BlockState> ALL;
	private static final Strategy<BlockState> BLOCKS;
	/** States whose shapes matter: nothing full, nothing empty. */
	static final List<BlockState> SHAPED;

	static {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		BLOCKS = Strategy.createForBlockStates(Block.BLOCK_STATE_REGISTRY);
		ALL = StreamSupport.stream(Block.BLOCK_STATE_REGISTRY.spliterator(), false).toList();
		SHAPED = ALL.stream().filter(state -> state.getBlock().hasDynamicShape() || state.canOcclude() && state.useShapeForLightOcclusion())
				.toList();
	}

	private Chunks() {}

	/** @param air how much of it stays empty, from 0 to 1 */
	static ProtoChunk random(Random random, int x, int z, double air) {
		var sections = new LevelChunkSection[HEIGHT.getSectionsCount()];
		for (int i = 0; i < sections.length; i++) {
			var states = new PalettedContainer<>(Blocks.AIR.defaultBlockState(), BLOCKS);
			int kind = random.nextInt(8);
			if (kind == 0) {
				var only = pick(random);
				states = new PalettedContainer<>(only, BLOCKS);
			} else if (kind > 1) {
				var few = new BlockState[1 + random.nextInt(kind == 2 ? 600 : 20)];
				for (int k = 0; k < few.length; k++) {
					few[k] = pick(random);
				}
				for (int block = 0; block < 4096; block++) {
					if (random.nextDouble() >= air) {
						states.getAndSetUnchecked(block & 15, block >> 8, block >> 4 & 15, few[random.nextInt(few.length)]);
					}
				}
			}
			sections[i] = new LevelChunkSection(states, null);
		}
		return chunk(sections, x, z);
	}

	static ProtoChunk full(BlockState state, int x, int z) {
		var sections = new LevelChunkSection[HEIGHT.getSectionsCount()];
		for (int i = 0; i < sections.length; i++) {
			sections[i] = new LevelChunkSection(new PalettedContainer<>(state, BLOCKS), null);
		}
		return chunk(sections, x, z);
	}

	static int bottom(ChunkAccess chunk) {
		return chunk.getMinY();
	}

	static void put(ChunkAccess chunk, BlockPos pos, Block block) {
		chunk.setBlockState(pos, block.defaultBlockState());
	}

	private static ProtoChunk chunk(LevelChunkSection[] sections, int x, int z) {
		return new ProtoChunk(new ChunkPos(x, z), UpgradeData.EMPTY, sections, null, null, HEIGHT, null, null);
	}

	private static BlockState pick(Random random) {
		var from = random.nextInt(3) == 0 ? ALL : SHAPED;
		return from.get(random.nextInt(from.size()));
	}
}
