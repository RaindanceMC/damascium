package de.raindancer118.damascium.memory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.raindancer118.damascium.sharing.Containers;
import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.ThreadingDetector;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.WallSide;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.Strategy;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** What is equal is there once, and still says the same. */
class SharingTest {
	@BeforeAll
	static void minecraft() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	private static VoxelShape shape(BlockState state, boolean collision) {
		return collision ? state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO, CollisionContext.empty())
				: state.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
	}

	/** Whether the middle of this sixteenth of a block belongs to the wall, from what a wall looks like. */
	private static boolean isWall(BlockState state, int x, int y, int z, boolean collision) {
		if (state.getValue(WallBlock.UP) && x >= 4 && x < 12 && z >= 4 && z < 12 && y < (collision ? 24 : 16)) {
			return true;
		}
		for (var side : Direction.Plane.HORIZONTAL) {
			var height = state.getValue(WallBlock.PROPERTY_BY_DIRECTION.get(side));
			// How far to this side, and how far across
			int along = switch (side) {
				case NORTH -> z;
				case SOUTH -> 15 - z;
				case WEST -> x;
				default -> 15 - x;
			};
			int across = side.getAxis() == Direction.Axis.Z ? x : z;
			if (height != WallSide.NONE && along < 11 && across >= 5 && across < 11
					&& y < (collision ? 24 : height == WallSide.TALL ? 16 : 14)) {
				return true;
			}
		}
		return false;
	}

	@Test
	void wallsShareTheirShapes() {
		var first = Blocks.COBBLESTONE_WALL.getStateDefinition().getPossibleStates();
		int walls = 0;
		for (var block : BuiltInRegistries.BLOCK) {
			if (!(block instanceof WallBlock)) {
				continue;
			}
			walls++;
			var states = block.getStateDefinition().getPossibleStates();
			assertEquals(first.size(), states.size());
			for (int i = 0; i < states.size(); i++) {
				assertSame(shape(first.get(i), false), shape(states.get(i), false));
				assertSame(shape(first.get(i), true), shape(states.get(i), true));
			}
		}
		assertTrue(walls >= 25);
	}

	@Test
	void wallsHaveTheShapeOfWalls() {
		for (var state : Blocks.COBBLESTONE_WALL.getStateDefinition().getPossibleStates()) {
			for (boolean collision : new boolean[] {false, true}) {
				var boxes = shape(state, collision).toAabbs();
				for (int at = 0; at < 16 * 16 * 25; at++) {
					int x = at & 15, z = at >> 4 & 15, y = at >> 8;
					double middleX = (x + 0.5) / 16, middleY = (y + 0.5) / 16, middleZ = (z + 0.5) / 16;
					assertEquals(isWall(state, x, y, z, collision), boxes.stream().anyMatch(box -> box.contains(middleX, middleY, middleZ)),
							() -> state + " " + x + " " + y + " " + z);
				}
			}
		}
	}

	private static StructureTemplate structure(List<BlockPos> places) {
		var tag = new CompoundTag();
		var blocks = new ListTag();
		for (var place : places) {
			var block = new CompoundTag();
			var pos = new ListTag();
			for (int value : new int[] {place.getX(), place.getY(), place.getZ()}) {
				pos.add(IntTag.valueOf(value));
			}
			block.put("pos", pos);
			block.putInt("state", 0);
			blocks.add(block);
		}
		var palette = new ListTag();
		palette.add(NbtUtils.writeBlockState(Blocks.STONE.defaultBlockState()));
		tag.put("palette", palette);
		tag.put("blocks", blocks);
		return Containers.structure(tag);
	}

	@SuppressWarnings("unchecked")
	private static List<BlockPos> places(StructureTemplate structure) throws ReflectiveOperationException {
		var field = StructureTemplate.class.getDeclaredField("palettes");
		field.setAccessible(true);
		return ((List<StructureTemplate.Palette>) field.get(structure)).getFirst().blocks().stream()
				.map(StructureTemplate.StructureBlockInfo::pos).toList();
	}

	@Test
	void structuresShareTheirPositions() throws ReflectiveOperationException {
		var wanted = List.of(new BlockPos(0, 0, 0), new BlockPos(3, 1, 2), new BlockPos(40, 1, 2));
		List<BlockPos> one = places(structure(wanted)), other = places(structure(wanted));
		assertEquals(wanted, one);
		assertEquals(wanted, other);
		assertSame(one.get(0), other.get(0));
		assertSame(one.get(1), other.get(1));
	}

	private static PalettedContainer<BlockState> blocks() {
		return new PalettedContainer<>(Blocks.AIR.defaultBlockState(), Strategy.createForBlockStates(Block.BLOCK_STATE_REGISTRY));
	}

	@Test
	void emptySectionsShareWhatTheyStore() {
		var one = blocks();
		var other = blocks();
		assertSame(one.data.storage(), other.data.storage());
		one.set(1, 2, 3, Blocks.STONE.defaultBlockState());
		assertEquals(Blocks.STONE.defaultBlockState(), one.get(1, 2, 3));
		assertEquals(Blocks.AIR.defaultBlockState(), other.get(1, 2, 3));
	}

	@Test
	void containersOnlyHaveADetectorAfterACollision() throws ReflectiveOperationException {
		var field = PalettedContainer.class.getDeclaredField("threadingDetector");
		field.setAccessible(true);
		var blocks = blocks();
		blocks.set(1, 2, 3, Blocks.STONE.defaultBlockState());
		assertSame(null, field.get(blocks));
		blocks.acquire();
		var second = new Thread(() -> assertThrows(RuntimeException.class, blocks::acquire));
		second.start();
		while (second.getState() != Thread.State.WAITING) {
			Thread.onSpinWait();
		}
		assertThrows(RuntimeException.class, blocks::release);
		assertTrue(field.get(blocks) instanceof ThreadingDetector);
	}
}
