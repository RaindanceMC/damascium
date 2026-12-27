package de.raindancer118.damascium.card;

import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.CubeMapTexture;
import net.minecraft.client.renderer.texture.TextureContents;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Util;
import org.slf4j.Logger;

/**
 * The landscape behind the menus takes 24 MB on the graphics card. While the player is in a world it goes, and it is read in again while
 * the world is being left, before the first menu needs it. See docs/PROOF.md, lemma 47.
 */
public final class TitlePicture extends CubeMapTexture {
	private static final Logger LOG = LogUtils.getLogger();

	private static final AtomicReference<CompletableFuture<TextureContents>> AHEAD = new AtomicReference<>();

	private static volatile Identifier place;

	/** @param location of the picture */
	public TitlePicture(Identifier location) {
		super(location);
		forget(AHEAD.getAndSet(null));
		place = location;
	}

	/** From here on the picture may be needed soon. */
	public static void prepare(Minecraft minecraft) {
		if (place != null && AHEAD.get() == null) {
			var from = minecraft.getResourceManager();
			var picture = new CubeMapTexture(place);
			AHEAD.set(CompletableFuture.supplyAsync(() -> {
				try {
					return picture.loadContents(from);
				} catch (IOException failure) {
					throw new UncheckedIOException(failure);
				}
			}, Util.backgroundExecutor()));
		}
	}

	private static void forget(CompletableFuture<TextureContents> prepared) {
		if (prepared != null) {
			prepared.thenAccept(TextureContents::close);
		}
	}

	/** Before 26.4 nobody reads in a picture that is registered but not there. */
	public void arrive(TextureManager textures) {
		if (texture == null) {
			textures.registerAndLoad(resourceId(), this);
		}
	}

	@Override
	public TextureContents loadContents(ResourceManager from) throws IOException {
		var prepared = AHEAD.getAndSet(null);
		if (prepared != null && Minecraft.getInstance().isSameThread()) {
			try {
				return prepared.join();
			} catch (CompletionException failure) {
				LOG.warn("Reading the title picture again", failure);
			}
		} else {
			// Another thread asks when the packs have changed
			forget(prepared);
		}
		return super.loadContents(from);
	}
}
