package de.raindancer118.damascium.effects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class HingedTest {
	@BeforeAll
	static void start() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	private static AABB box(BlockState state) {
		return state.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).bounds();
	}

	/** Turned back by a quarter, the block has to be exactly where it was before. */
	private static void check(BlockState before, BlockState now) {
		var hinge = Hinged.between(box(before), box(now));
		assertNotNull(hinge, before + " " + now);
		var turn = new Matrix4f().translate((float) hinge.x(), (float) hinge.y(), (float) hinge.z())
				.rotate(hinge.axis().rotationDegrees(hinge.turn())).translate((float) -hinge.x(), (float) -hinge.y(), (float) -hinge.z());
		var from = box(now);
		var least = new Vector3f();
		var most = new Vector3f();
		turn.transformAab(new Vector3f((float) from.minX, (float) from.minY, (float) from.minZ),
				new Vector3f((float) from.maxX, (float) from.maxY, (float) from.maxZ), least, most);
		var wanted = box(before);
		assertEquals(0, least.distance((float) wanted.minX, (float) wanted.minY, (float) wanted.minZ), 1e-4, before + " " + least);
		assertEquals(0, most.distance((float) wanted.maxX, (float) wanted.maxY, (float) wanted.maxZ), 1e-4, before + " " + most);
	}

	@Test
	void doorsAndTrapdoorsTurnFromWhereTheyWere() {
		for (var facing : Direction.Plane.HORIZONTAL) {
			for (var side : DoorHingeSide.values()) {
				var door = Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, facing).setValue(DoorBlock.HINGE, side);
				check(door, door.setValue(DoorBlock.OPEN, true));
				check(door.setValue(DoorBlock.OPEN, true), door);
			}
			for (var half : Half.values()) {
				var trapdoor = Blocks.OAK_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.FACING, facing)
						.setValue(TrapDoorBlock.HALF, half);
				check(trapdoor, trapdoor.setValue(TrapDoorBlock.OPEN, true));
				check(trapdoor.setValue(TrapDoorBlock.OPEN, true), trapdoor);
			}
		}
	}

	@Test
	void leavesAloneWhatHasNoHinge() {
		assertNull(Hinged.between(new AABB(0, 0, 0, 1, 1, 1), new AABB(0, 0, 0, 1, 0.5, 1)));
		assertNull(Hinged.between(new AABB(0, 0, 0, 0.1, 1, 1), new AABB(0.9, 0, 0, 1, 1, 1)));
	}
}
