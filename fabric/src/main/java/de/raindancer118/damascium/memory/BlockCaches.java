package de.raindancer118.damascium.memory;

import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.world.level.block.state.BlockBehaviour.BlockStateBase.Cache;

/** What block states work out about themselves. States with the same answers share them, see docs/proof/start.md, theorem 9. */
public final class BlockCaches {
	private record Answers(boolean solidRender, boolean skylight, int lightBlock, List<Integer> occlusion, int collision, boolean large,
			boolean full, int sturdy) {}

	/** Mods may keep something of their own in there, which nobody could compare. */
	static final boolean KNOWS_ALL = Arrays.stream(Cache.class.getDeclaredFields())
			.filter(field -> !Modifier.isStatic(field.getModifiers())).count() == Answers.class.getRecordComponents().length;
	private static final Map<Answers, Cache> CACHES = new ConcurrentHashMap<>();

	private BlockCaches() {}

	/** One of the caches with the same answers. */
	public static Cache intern(Cache cache) {
		if (cache.occlusionShapes != null) {
			for (int i = 0; i < cache.occlusionShapes.length; i++) {
				cache.occlusionShapes[i] = ShapePool.intern(cache.occlusionShapes[i]);
			}
		}
		cache.collisionShape = ShapePool.intern(cache.collisionShape);
		int sturdy = 0;
		for (int i = 0; i < cache.faceSturdy.length; i++) {
			sturdy |= cache.faceSturdy[i] ? 1 << i : 0;
		}
		if (!KNOWS_ALL || cache.faceSturdy.length > Integer.SIZE) {
			return cache;
		}
		var occlusion = cache.occlusionShapes == null ? null : Arrays.stream(cache.occlusionShapes).map(ShapePool::number).toList();
		return CACHES.computeIfAbsent(
				new Answers(cache.solidRender, cache.propagatesSkylightDown, cache.lightBlock, occlusion,
						ShapePool.number(cache.collisionShape), cache.largeCollisionShape, cache.isCollisionShapeFullBlock, sturdy),
				key -> cache);
	}

	/** Forgets which there are. They stay with the states that use them. */
	public static void clear() {
		CACHES.clear();
		ShapePool.clear();
	}
}
