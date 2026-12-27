package de.raindancer118.damascium.memory;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.world.level.block.state.BlockBehaviour.BlockStateBase.Cache;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Lets block states with the same answers about light, shapes and sides share one {@code Cache}, which Minecraft creates for each of the
 * 27,000 states. Theorem 9 of docs/proof/start.md.
 */
public final class BlockCaches {
	/**
	 * Everything that a cache holds.
	 *
	 * @param collision the {@link ShapePool#numberOf number} of the shape
	 * @param sturdy one bit for each entry of {@code faceSturdy}
	 */
	private record Content(int collision, boolean large, boolean full, int sturdy) {}

	private static final Map<Content, Cache> CACHES = new ConcurrentHashMap<>();
	private static final Map<List<Integer>, VoxelShape[]> SIDES = new ConcurrentHashMap<>();

	private BlockCaches() {}

	/** @return the first cache with the same content, or this one with the first shapes that are equal */
	public static Cache intern(Cache cache) {
		cache.collisionShape = ShapePool.intern(cache.collisionShape);
		if (cache.faceSturdy.length > Integer.SIZE) {
			return cache;
		}
		int sturdy = 0;
		for (int i = 0; i < cache.faceSturdy.length; i++) {
			sturdy |= cache.faceSturdy[i] ? 1 << i : 0;
		}
		return CACHES.computeIfAbsent(
				new Content(ShapePool.numberOf(cache.collisionShape), cache.largeCollisionShape, cache.isCollisionShapeFullBlock, sturdy),
				key -> cache);
	}

	/** One of the arrays with the same shapes. The given one stays as it is, Minecraft shares some between states itself. */
	public static VoxelShape[] intern(VoxelShape[] sides) {
		var pooled = Arrays.stream(sides).map(ShapePool::intern).toArray(VoxelShape[]::new);
		return SIDES.computeIfAbsent(Arrays.stream(pooled).map(ShapePool::numberOf).toList(), key -> pooled);
	}

	/** Forgets which caches there are. They stay with the states that use them. */
	public static void clear() {
		CACHES.clear();
		SIDES.clear();
		ShapePool.clear();
	}
}
