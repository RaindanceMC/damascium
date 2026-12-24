package de.raindancer118.damascium.world;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.EnumSet;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.ticks.ProtoChunkTicks;
import org.junit.jupiter.api.Test;

class HeightsTest {
	/** Counts how often somebody asks for a block. */
	private static final class Asked extends ProtoChunk {
		int count;

		Asked(ProtoChunk like) {
			super(like.getPos(), UpgradeData.EMPTY, like.getSections(), new ProtoChunkTicks<>(), new ProtoChunkTicks<>(), Chunks.HEIGHT,
					null, null);
		}

		@Override
		public BlockState getBlockState(BlockPos pos) {
			count++;
			return super.getBlockState(pos);
		}
	}

	@Test
	void looksForHeightsOnlyIfOneIsMissing() {
		var chunk = new Asked(Chunks.random(new Random(5), 0, 0, .9));
		Heightmap.primeHeightmaps(chunk, EnumSet.noneOf(Heightmap.Types.class));
		assertEquals(0, chunk.count);
		assertEquals(0, chunk.getHeightmaps().size());
		Heightmap.primeHeightmaps(chunk, EnumSet.of(Heightmap.Types.WORLD_SURFACE));
		assertEquals(1, chunk.getHeightmaps().size());
	}
}
