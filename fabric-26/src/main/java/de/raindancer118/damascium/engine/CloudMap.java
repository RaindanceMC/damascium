package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import java.io.IOException;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.resources.Identifier;

/** Where Minecraft's clouds are, as a picture. Tells the land below them how much light is left. */
final class CloudMap implements AutoCloseable {
	private static final Identifier TEXTURE = Identifier.withDefaultNamespace("textures/environment/clouds.png");
	/** Minecraft leaves out what is thinner. */
	private static final int LEAST_ALPHA = 32;

	private final TextureResources texture;
	final int width;
	final int height;

	private CloudMap(NativeImage clouds) {
		width = clouds.getWidth();
		height = clouds.getHeight();
		try (var shares = clouds.mappedCopy(color -> color >>> 24 >= LEAST_ALPHA ? -1 : 0)) {
			texture = TextureResources.from2dImage(() -> "Damascium clouds", shares);
		}
	}

	/** @return null if there is no such picture */
	static CloudMap read() {
		try (var stream = Minecraft.getInstance().getResourceManager().open(TEXTURE); var image = NativeImage.read(stream)) {
			return new CloudMap(image);
		} catch (IOException missing) {
			return null;
		}
	}

	GpuTextureView view() {
		return texture.textureView();
	}

	@Override
	public void close() {
		texture.close();
	}
}
