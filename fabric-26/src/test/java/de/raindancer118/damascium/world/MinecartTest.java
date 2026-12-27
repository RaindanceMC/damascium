package de.raindancer118.damascium.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.raindancer118.damascium.Bare;
import de.raindancer118.damascium.Nowhere;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.vehicle.minecart.Minecart;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.level.BlockCollisions;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RailBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** With the new way minecarts move, they pass the block below their rail and the one a slope leads into. */
class MinecartTest {
	/** Only made with {@link Chunks#empty}. */
	private static final class World extends Nowhere {
		private Place place;

		@Override
		public BlockState getBlockState(BlockPos pos) {
			return place.getBlockState(pos);
		}

		@Override
		public FeatureFlagSet enabledFeatures() {
			return FeatureFlagSet.of(FeatureFlags.VANILLA, FeatureFlags.MINECART_IMPROVEMENTS);
		}
	}

	@BeforeAll
	static void knowRails() throws ReflectiveOperationException {
		assertTrue(Chunks.ALL.size() > 1000);
		var bind = Holder.Reference.class.getDeclaredMethod("bindTags", java.util.Collection.class);
		bind.setAccessible(true);
		bind.invoke(Blocks.RAIL.builtInRegistryHolder(), List.of(BlockTags.RAILS));
	}

	@Test
	void passWhatMinecraftLetsThemPass() {
		var random = new Random(4);
		int passed = 0;
		var world = Bare.make(World.class);
		world.place = Place.full(Blocks.STONE.defaultBlockState());
		var cart = new Minecart(EntityTypes.MINECART, world);
		for (int i = 0; i < 500; i++) {
			var rail = new BlockPos(random.nextInt(40) - 12, random.nextInt(80) - 24, random.nextInt(40) - 12);
			var shape = RailShape.values()[random.nextInt(RailShape.values().length)];
			var chunk = world.place.chunks()[((rail.getZ() >> 4) + 1) * 3 + (rail.getX() >> 4) + 1];
			chunk.getSection(chunk.getSectionIndex(rail.getY())).setBlockState(rail.getX() & 15, rail.getY() & 15, rail.getZ() & 15,
					Blocks.RAIL.defaultBlockState().setValue(RailBlock.SHAPE, shape));
			cart.setPos(rail.getX() + 0.5, rail.getY() + 0.0625, rail.getZ() + 0.5);
			var box = new AABB(rail).inflate(random.nextDouble(), random.nextDouble(), random.nextDouble());
			var expected = new ArrayList<VoxelShape>();
			new BlockCollisions<>(world.place, cart, box, false, (pos, found) -> found).forEachRemaining(expected::add);
			var found = BlockColliders.collect(world.place, cart, box, List.of());
			assertEquals(expected.stream().map(VoxelShape::toAabbs).toList(), found.stream().map(VoxelShape::toAabbs).toList());
			passed += BlockColliders.collect(world.place, null, box, List.of()).size() - found.size();
		}
		assertTrue(passed > 300, passed + " passed");
	}
}
