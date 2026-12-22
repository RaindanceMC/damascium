package de.raindancer118.damascium.world;

import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/** Questions about the few blocks around an entity, without a stream for each of them. */
public final class Around {
	private Around() {
	}

	public static boolean none(BlockGetter level, AABB box, Predicate<BlockState> wanted) {
		int toX = Mth.floor(box.maxX), toY = Mth.floor(box.maxY), toZ = Mth.floor(box.maxZ);
		var pos = new BlockPos.MutableBlockPos();
		for (int z = Mth.floor(box.minZ); z <= toZ; z++) {
			for (int y = Mth.floor(box.minY); y <= toY; y++) {
				for (int x = Mth.floor(box.minX); x <= toX; x++) {
					if (wanted.test(level.getBlockState(pos.set(x, y, z)))) {
						return false;
					}
				}
			}
		}
		return true;
	}
}
