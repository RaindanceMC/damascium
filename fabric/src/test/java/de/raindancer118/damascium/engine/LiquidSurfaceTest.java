package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Random;
import net.minecraft.SharedConstants;
import net.minecraft.client.renderer.block.LiquidBlockRenderer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** What {@link LiquidSurface} relies on: Minecraft draws still liquids away from any shore the same everywhere. */
class LiquidSurfaceTest {
	private static final class Sprite extends TextureAtlasSprite {
		private Sprite() {
			super(null, null, 0, 0, 0, 0);
		}

		@Override
		public float getU(float u) {
			return 0.25F + u / 64;
		}

		@Override
		public float getV(float v) {
			return 0.5F + v / 64;
		}

		@Override
		public float uvShrinkRatio() {
			return 4 / 1024F;
		}
	}

	/** Water or lava around one block, air above, and beyond that anything. */
	private record Lake(BlockPos middle, BlockState liquid, BlockState below, long seed, int color, int light)
			implements BlockAndTintGetter {
		@Override
		public BlockState getBlockState(BlockPos pos) {
			int x = Math.abs(pos.getX() - middle.getX());
			int y = pos.getY() - middle.getY();
			int z = Math.abs(pos.getZ() - middle.getZ());
			if (x <= 1 && z <= 1 && (y == 0 || y == 1)) {
				return y == 0 ? liquid : Blocks.AIR.defaultBlockState();
			}
			if (x == 0 && z == 0 && y == -1) {
				return below;
			}
			var others = new Block[] {Blocks.STONE, Blocks.WATER, Blocks.LAVA, Blocks.AIR, Blocks.OAK_LEAVES};
			return others[new Random(seed ^ pos.asLong()).nextInt(others.length)].defaultBlockState();
		}

		@Override
		public FluidState getFluidState(BlockPos pos) {
			return getBlockState(pos).getFluidState();
		}

		@Override
		public BlockEntity getBlockEntity(BlockPos pos) {
			return null;
		}

		@Override
		public float getShade(Direction direction, boolean shaded) {
			return direction == Direction.UP ? 1 : 0.5F;
		}

		@Override
		public LevelLightEngine getLightEngine() {
			return null;
		}

		@Override
		public int getBrightness(LightLayer layer, BlockPos pos) {
			return layer == LightLayer.SKY ? light : 15 - light;
		}

		@Override
		public int getBlockTint(BlockPos pos, ColorResolver resolver) {
			return color;
		}

		@Override
		public int getHeight() {
			return 16;
		}

		@Override
		public int getMinBuildHeight() {
			return 0;
		}
	}

	private static LiquidBlockRenderer renderer;

	@BeforeAll
	static void start() throws ReflectiveOperationException {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		renderer = new LiquidBlockRenderer();
		for (var name : new String[] {"lavaIcons", "waterIcons"}) {
			var field = LiquidBlockRenderer.class.getDeclaredField(name);
			field.setAccessible(true);
			var icons = (TextureAtlasSprite[]) field.get(renderer);
			icons[0] = icons[1] = MeshSinkTest.bare(Sprite.class);
		}
	}

	private static int[] draw(Lake lake) {
		var sink = new MeshSink();
		sink.start(MeshStyle.MINECRAFT);
		sink.begin(Layer.TRANSLUCENT);
		sink.record(true);
		var pos = lake.middle;
		renderer.tesselate(lake, pos, sink, lake.liquid, lake.liquid.getFluidState());
		return sink.recorded(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15);
	}

	@Test
	void blocksAwayFromTheShoreLookTheSame() {
		var random = new Random(118);
		for (var block : new Block[] {Blocks.WATER, Blocks.LAVA}) {
			var liquid = block.defaultBlockState();
			for (int light = 0; light < 16; light++) {
				int color = random.nextInt(1 << 24);
				var first = draw(new Lake(BlockPos.ZERO, liquid, Blocks.STONE.defaultBlockState(), 0, color, light));
				assertEquals(2 * Quads.INTS, first.length, "from above and from below");
				for (int i = 0; i < 500; i++) {
					var pos = new BlockPos(random.nextInt(16), random.nextInt(16), random.nextInt(16));
					var below = random.nextBoolean() ? liquid : Blocks.SAND.defaultBlockState();
					assertArrayEquals(first, draw(new Lake(pos, liquid, below, random.nextLong(), color, light)));
				}
			}
		}
	}
}
