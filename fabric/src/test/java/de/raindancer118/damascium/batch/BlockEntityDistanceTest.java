package de.raindancer118.damascium.batch;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

class BlockEntityDistanceTest {
	private static final Vec3 CAMERA = new Vec3(0.5, 0.5, 0.5);

	@Test
	void theShareShortensTheReach() {
		assertTrue(BlockEntityDistance.isWithin(new BlockPos(89, 0, 0), CAMERA, 128, 70));
		assertFalse(BlockEntityDistance.isWithin(new BlockPos(90, 0, 0), CAMERA, 128, 70));
	}

	@Test
	void allOfItIsTheWholeReach() {
		assertTrue(BlockEntityDistance.isWithin(new BlockPos(0, 0, 127), CAMERA, 128, 100));
		assertFalse(BlockEntityDistance.isWithin(new BlockPos(0, 0, 128), CAMERA, 128, 100));
	}
}
