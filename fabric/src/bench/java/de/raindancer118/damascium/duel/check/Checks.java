package de.raindancer118.damascium.duel.check;

import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.LongAdder;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.CollisionGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.slf4j.Logger;

/**
 * -Dduel.check=true: while the game runs, every answer of the shortcuts in the world is compared with the long way. Differences are errors
 * in the log, and at the end of each spot it says how many answers there were.
 */
public final class Checks {
	private static final Logger LOGGER = LogUtils.getLogger();
	private static final Map<String, LongAdder> SAME = new ConcurrentHashMap<>();
	private static final Map<String, LongAdder> DIFFERENT = new ConcurrentHashMap<>();

	private Checks() {}

	public static void same(String what, boolean same, Supplier<String> details) {
		(same ? SAME : DIFFERENT).computeIfAbsent(what, key -> new LongAdder()).increment();
		if (!same && DIFFERENT.get(what).sum() <= 5) {
			LOGGER.error("Wrong answer of {}: {}", what, details.get());
		}
	}

	public static void print() {
		if (Boolean.getBoolean("duel.check")) {
			System.out.println("DUEL checks: same " + new TreeMap<>(SAME) + ", different " + new TreeMap<>(DIFFERENT));
		}
	}

	record Hit(BlockPos pos, VoxelShape shape) {}

	/** Looks at every block, without knowing anything about sections. */
	static List<Hit> blocks(CollisionGetter level, Entity entity, AABB box) {
		var hits = new ArrayList<Hit>();
		var context = entity == null ? CollisionContext.empty() : CollisionContext.of(entity);
		var boxShape = Shapes.create(box);
		int fromX = Mth.floor(box.minX - 1e-7) - 1, toX = Mth.floor(box.maxX + 1e-7) + 1;
		int fromY = Mth.floor(box.minY - 1e-7) - 1, toY = Mth.floor(box.maxY + 1e-7) + 1;
		int fromZ = Mth.floor(box.minZ - 1e-7) - 1, toZ = Mth.floor(box.maxZ + 1e-7) + 1;
		for (int z = fromZ; z <= toZ; z++) {
			for (int y = fromY; y <= toY; y++) {
				for (int x = fromX; x <= toX; x++) {
					int edges = (x == fromX || x == toX ? 1 : 0) + (y == fromY || y == toY ? 1 : 0) + (z == fromZ || z == toZ ? 1 : 0);
					var chunk = edges == 3 ? null : level.getChunkForCollisions(x >> 4, z >> 4);
					if (chunk == null) {
						continue;
					}
					var pos = new BlockPos(x, y, z);
					var state = chunk.getBlockState(pos);
					if (edges == 1 && !state.hasLargeCollisionShape() || edges == 2 && !state.is(Blocks.MOVING_PISTON)) {
						continue;
					}
					var own = state.getCollisionShape(level, pos, context);
					var shape = own.move(x, y, z);
					// Minecraft only forgives a tiny overlap with other shapes than full blocks
					if (own == Shapes.block() ? box.intersects(x, y, z, x + 1.0, y + 1.0, z + 1.0)
							: !shape.isEmpty() && Shapes.joinIsNotEmpty(shape, boxShape, BooleanOp.AND)) {
						hits.add(new Hit(pos, shape));
					}
				}
			}
		}
		return hits;
	}
}
