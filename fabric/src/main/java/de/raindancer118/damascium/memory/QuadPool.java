package de.raindancer118.damascium.memory;

import de.raindancer118.damascium.platform.Additions;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;

/**
 * Every variant of a block bakes its own faces, and many come out the same. Of equal ones only the first is kept, and so are the lists
 * they are in. Faces are never changed after baking. FerriteCore (MIT) had the idea of sharing the corners. For any number of threads.
 */
public final class QuadPool {
	private record Content(int[] corners, int tint, Direction side, TextureAtlasSprite sprite, boolean shade, boolean flat) {
		@Override
		public boolean equals(Object other) {
			return other instanceof Content content && tint == content.tint && side == content.side && sprite == content.sprite
					&& shade == content.shade && flat == content.flat
					&& Arrays.equals(corners, content.corners);
		}

		@Override
		public int hashCode() {
			return ((Arrays.hashCode(corners) * 31 + tint) * 31 + System.identityHashCode(sprite)) * 31 + Objects.hashCode(side);
		}
	}

	// Minecraft alone has about 50,000 different faces, growing up to that takes longer than looking them up
	private final Map<Content, BakedQuad> quads = new ConcurrentHashMap<>(80_000);
	private final Map<List<BakedQuad>, List<BakedQuad>> lists = new ConcurrentHashMap<>(27_000);
	private final Map<Map<Direction, List<BakedQuad>>, Map<Direction, List<BakedQuad>>> sides = new ConcurrentHashMap<>(27_000);

	private BakedQuad share(BakedQuad quad) {
		// What another mod made of it may hold more than what is compared here
		if (quad.getClass() != BakedQuad.class) {
			return quad;
		}
		return quads.computeIfAbsent(new Content(quad.getVertices(), quad.getTintIndex(), quad.getDirection(), quad.getSprite(),
				quad.isShade(), Additions.isFlat(quad)), key -> quad);
	}

	/** The same faces in the same order. */
	public List<BakedQuad> share(List<BakedQuad> faces) {
		var shared = new BakedQuad[faces.size()];
		for (int i = 0; i < shared.length; i++) {
			shared[i] = share(faces.get(i));
		}
		// Faces do not override equals, so this compares them by identity
		return lists.computeIfAbsent(List.of(shared), key -> key);
	}

	public Map<Direction, List<BakedQuad>> share(Map<Direction, List<BakedQuad>> faces) {
		var shared = new EnumMap<Direction, List<BakedQuad>>(Direction.class);
		faces.forEach((side, list) -> shared.put(side, share(list)));
		return sides.computeIfAbsent(shared, key -> key);
	}
}
