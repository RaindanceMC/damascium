package de.raindancer118.damascium.shading;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.backend.opengl.GlTexture;
import de.raindancer118.damascium.shaders.TextureSource;
import java.io.IOException;
import java.util.function.IntSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureContents;
import net.minecraft.client.renderer.texture.TextureHandle;
import net.minecraft.client.renderer.texture.TextureProvider2d;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.level.MoonPhase;

/** The textures of Minecraft that packs ask for by the names of 1.21.1. */
final class GameTextures {
	private static final String SKY = "textures/environment/";
	private static final String SUN = "minecraft:" + SKY + "sun.png";
	private static final String MOONS = "minecraft:" + SKY + "moon_phases.png";

	private GameTextures() {}

	/** @return the texture as OpenGL knows it, 0 as long as there is none. To be asked on the render thread */
	static IntSupplier named(TextureSource source) {
		if (source.isLightMap()) {
			return () -> number(Minecraft.getInstance().gameRenderer.levelLightmap().texture());
		}
		var asked = Identifier.parse(source.path());
		return switch (asked.toString()) {
			case SUN -> kept(Identifier.withDefaultNamespace(SKY + "celestial/sun.png"));
			case MOONS -> new IntSupplier() {
				private boolean isThere;

				@Override
				public int getAsInt() {
					if (!isThere) {
						isThere = true;
						// A resource pack may still have it
						if (Minecraft.getInstance().getResourceManager().getResource(asked).isEmpty()) {
							Minecraft.getInstance().getTextureManager().registerProvider(asked, new Moons());
						}
					}
					return keptNow(asked);
				}
			};
			default -> kept(asked);
		};
	}

	private static IntSupplier kept(Identifier name) {
		return () -> keptNow(name);
	}

	private static int keptNow(Identifier name) {
		return number(Minecraft.getInstance().getTextureManager().getTexture(name).textureView().texture());
	}

	/** @return 0 for a texture that is not there yet */
	static int id(TextureHandle texture) {
		return texture == null ? 0 : number(texture.textureView().texture());
	}

	static int id(TextureAtlas atlas) {
		return id(atlas.getTexture());
	}

	/** @return what is known under a name, null if that is a single picture */
	static TextureAtlas atlas(Identifier name) {
		var known = Minecraft.getInstance().getAtlasManager().atlasByTexture.get(name);
		return known == null ? null : known.atlas();
	}

	private static int number(GpuTexture texture) {
		return texture instanceof GlTexture there ? there.glId() : 0;
	}

	/** All phases in one picture, as they were before each became its own. */
	private static final class Moons extends TextureProvider2d {
		private static final int COLUMNS = 4;
		private static final int ROWS = 2;

		@Override
		public TextureContents prepareState(ResourceManager resources, Identifier name) throws IOException {
			NativeImage all = null;
			for (var phase : MoonPhase.values()) {
				var file = Identifier.withDefaultNamespace(SKY + "celestial/moon/" + phase.getSerializedName() + ".png");
				try (var one = TextureContents.load(resources, file)) {
					var image = one.image();
					if (all == null) {
						all = new NativeImage(image.getWidth() * COLUMNS, image.getHeight() * ROWS, true);
					}
					var width = Math.min(image.getWidth(), all.getWidth() / COLUMNS);
					var height = Math.min(image.getHeight(), all.getHeight() / ROWS);
					image.copyRect(all, 0, 0, phase.index() % COLUMNS * (all.getWidth() / COLUMNS),
							phase.index() / COLUMNS * (all.getHeight() / ROWS), width, height, false, false);
				} catch (IOException e) {
					if (all != null) {
						all.close();
					}
					throw e;
				}
			}
			return new TextureContents(all, null);
		}
	}
}
