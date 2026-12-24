package de.raindancer118.damascium.memory;

import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.world.level.block.state.BlockBehaviour.BlockStateBase.Cache;

/**
 * Lets block states with the same answers about light, shapes and sides share one {@code Cache}, which Minecraft creates for each of the
 * 27,000 states. Theorem 9 of docs/proof/start.md.
 */
public final class BlockCaches {
	/**
	 * Everything that a cache holds.
	 *
	 * @param occlusion the {@link ShapePool#numberOf numbers} of the shapes, null if there are none
	 * @param collision the number of the shape
	 * @param sturdy one bit for each entry of {@code faceSturdy}
	 */
	private record Content(boolean solidRender, boolean skylight, int lightBlock, List<Integer> occlusion, int collision, boolean large,
			boolean full, int sturdy) {}

	/** False if a mod keeps something of its own in the caches, which nobody could compare. */
	static final boolean ARE_FIELDS_KNOWN = Arrays.stream(Cache.class.getDeclaredFields())
			.filter(field -> !Modifier.isStatic(field.getModifiers())).count() == Content.class.getRecordComponents().length;
	private static final Map<Content, Cache> CACHES = new ConcurrentHashMap<>();

	private BlockCaches() {}

	/** @return the first cache with the same content, or this one with the first shapes that are equal */
	public static Cache intern(Cache cache) {
		internShapes(cache);
		if (!ARE_FIELDS_KNOWN || cache.faceSturdy.length > Integer.SIZE) {
			return cache;
		}
		int sturdy = 0;
		for (int i = 0; i < cache.faceSturdy.length; i++) {
			sturdy |= cache.faceSturdy[i] ? 1 << i : 0;
		}
		var occlusion = cache.occlusionShapes == null ? null : Arrays.stream(cache.occlusionShapes).map(ShapePool::numberOf).toList();
		return CACHES.computeIfAbsent(
				new Content(cache.solidRender, cache.propagatesSkylightDown, cache.lightBlock, occlusion,
						ShapePool.numberOf(cache.collisionShape), cache.largeCollisionShape, cache.isCollisionShapeFullBlock, sturdy),
				key -> cache);
	}

	private static void internShapes(Cache cache) {
		if (cache.occlusionShapes != null) {
			for (int i = 0; i < cache.occlusionShapes.length; i++) {
				cache.occlusionShapes[i] = ShapePool.intern(cache.occlusionShapes[i]);
			}
		}
		cache.collisionShape = ShapePool.intern(cache.collisionShape);
	}

	/** Forgets which caches there are. They stay with the states that use them. */
	public static void clear() {
		CACHES.clear();
		ShapePool.clear();
	}
}
