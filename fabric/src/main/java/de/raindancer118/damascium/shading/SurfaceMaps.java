package de.raindancer118.damascium.shading;

import de.raindancer118.damascium.shading.SurfaceMap.Kind;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import java.io.IOException;
import java.util.Optional;
import java.util.Properties;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;

/**
 * What resource packs tell shader packs about a texture besides its colors. Next to "stone.png" lies "stone_n.png" with the slopes of the
 * surface, and "stone_s.png" with how it shines and glows.
 *
 * <p>Nothing is read before a shader pack asks for it, and then only for textures that are drawn.
 */
public final class SurfaceMaps {
	private static final Kind[] KINDS = Kind.values();
	private static final ResourceLocation FORMAT = ResourceLocation.withDefaultNamespace("optifine/texture.properties");

	/**
	 * @param source null if nobody knows what the texture is
	 * @param maps by kind, null for those that no resource pack has
	 */
	private record Entry(AbstractTexture source, int id, SurfaceMap[] maps) {
		/** Whether the number still belongs to that texture. */
		boolean isValid() {
			return source == null || source.id == id;
		}

		void delete() {
			for (var map : maps) {
				if (map != null) {
					map.delete();
				}
			}
		}
	}

	private static final Int2ObjectOpenHashMap<Entry> BY_TEXTURE = new Int2ObjectOpenHashMap<>();
	/** The atlas of the blocks is the one that moves most, and the only one whose maps do. */
	private static Entry blocks;

	private SurfaceMaps() {}

	/**
	 * Puts the maps of a texture where the programs of a pack look for them.
	 * @param nothing by kind, a texture that says nothing special
	 */
	static void bind(TextureUnits units, int texture, int[] nothing) {
		var entry = BY_TEXTURE.get(texture);
		if (entry == null || !entry.isValid()) {
			entry = find(texture);
			var before = BY_TEXTURE.put(texture, entry);
			if (before != null) {
				before.delete();
			}
		}
		for (var kind : KINDS) {
			var map = entry.maps[kind.ordinal()];
			int found = map == null ? 0 : map.texture();
			units.bind(kind.unit, found == 0 ? nothing[kind.ordinal()] : found);
		}
	}

	private static Entry find(int texture) {
		var maps = new SurfaceMap[KINDS.length];
		for (var known : Minecraft.getInstance().getTextureManager().byPath.entrySet()) {
			if (known.getValue().id != texture) {
				continue;
			}
			for (var kind : KINDS) {
				maps[kind.ordinal()] = known.getValue() instanceof TextureAtlas atlas
						? ofAtlas(kind, atlas)
						: SurfaceMap.ofTexture(kind, known.getKey());
			}
			var entry = new Entry(known.getValue(), texture, maps);
			if (known.getKey().equals(TextureAtlas.LOCATION_BLOCKS)) {
				blocks = entry;
			}
			return entry;
		}
		return new Entry(null, texture, maps);
	}

	private static SurfaceMap ofAtlas(Kind kind, TextureAtlas atlas) {
		var size = new int[2];
		AtlasSizes.size(atlas.id, size);
		return size[0] == 0 ? null
				: SurfaceMap.ofAtlas(kind, atlas.texturesByName.values(), size[0], size[1], AtlasSizes.levels(atlas.id));
	}

	/** A sprite of an atlas shows the frame of its animation that begins there. */
	public static void moved(SpriteContents contents, int fromX, int fromY) {
		if (blocks == null) {
			return;
		}
		for (var map : blocks.maps) {
			if (map != null) {
				map.moved(contents, fromX, fromY);
			}
		}
	}

	/** How the maps are meant, like "lab-pbr/1.3". Only few resource packs say so. */
	static Optional<String> format() {
		return Minecraft.getInstance().getResourceManager().getResource(FORMAT).flatMap(resource -> {
			var properties = new Properties();
			try (var in = resource.open()) {
				properties.load(in);
			} catch (IOException | IllegalArgumentException broken) {
				return Optional.empty();
			}
			return Optional.ofNullable(properties.getProperty("format"));
		});
	}

	/** The resource packs are others now, or textures have got the numbers of old ones. */
	static void forget() {
		BY_TEXTURE.values().forEach(Entry::delete);
		BY_TEXTURE.clear();
		blocks = null;
	}
}
