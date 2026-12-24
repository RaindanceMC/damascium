package de.raindancer118.damascium.ui;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.platform.Platform;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerList;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.world.level.storage.LevelResource;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL30C;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Where the player was last, with a picture of it. The title screen shows it and leads back there.
 *
 * <p>The picture is taken when the pause menu opens, because the world is still drawn then. Both are written to the disk when the player
 * leaves.
 */
public final class LastPlace {
	private static final Logger LOG = LoggerFactory.getLogger("Damascium");
	private static final Path FOLDER = Platform.configFolder().resolve("damascium");
	private static final Path PLACE_FILE = FOLDER.resolve("last-place.properties");
	private static final Path PICTURE_FILE = FOLDER.resolve("last-place.png");

	/** Null if there is none, or if {@link #load} was not called yet. */
	private static Place place;
	private static boolean isLoaded;
	/** Taken when the game was paused, on disk only once the player really leaves. */
	private static RenderTarget screenshot;
	private static Place screenshotPlace;
	private static boolean isScreenshotDue;
	/** The picture from the disk, for the time until this game has taken one itself. */
	private static DynamicTexture storedPicture;
	/** Otherwise every frame would try to read it again. */
	private static boolean isStoredPictureBroken;

	/** @param address of a server, or the folder of a world */
	private record Place(boolean isServer, String address, String name) {}

	private LastPlace() {}

	/** @return null if nobody wants to know, or if there is no way back: Realms have no address */
	private static Place currentPlace() {
		if (!Settings.get().titleScreen && !Settings.get().worldScreens) {
			return null;
		}
		var game = Minecraft.getInstance();
		var world = game.getSingleplayerServer();
		if (world != null) {
			return new Place(false, world.getWorldPath(LevelResource.ROOT).normalize().getFileName().toString(),
					world.getWorldData().getLevelName());
		}
		var server = game.getCurrentServer();
		return server == null || server.isRealm() ? null : new Place(true, server.ip, server.name);
	}

	private static Place load() {
		if (!isLoaded) {
			isLoaded = true;
			var stored = new Properties();
			try (var reader = Files.newBufferedReader(PLACE_FILE)) {
				stored.load(reader);
				place = new Place(Boolean.parseBoolean(stored.getProperty("server")), stored.getProperty("address", ""),
						stored.getProperty("name", ""));
			} catch (IOException | IllegalArgumentException nothingYet) {
				place = null;
			}
		}
		return place;
	}

	/** The pause menu opens, so the next finished picture of the world is a candidate. */
	public static void onPause() {
		screenshotPlace = currentPlace();
		isScreenshotDue = screenshotPlace != null;
	}

	/** Called when the world is drawn, but neither hand nor interface. */
	public static void onWorldDrawn() {
		if (isScreenshotDue) {
			isScreenshotDue = false;
			takeScreenshot(Minecraft.getInstance().getMainRenderTarget());
		}
	}

	private static void takeScreenshot(RenderTarget from) {
		if (screenshot == null || screenshot.width != from.width || screenshot.height != from.height) {
			if (screenshot != null) {
				screenshot.destroyBuffers();
			}
			screenshot = new TextureTarget(from.width, from.height, false, Minecraft.ON_OSX);
			screenshot.setFilterMode(GL11C.GL_LINEAR);
		}
		GlStateManager._glBindFramebuffer(GL30C.GL_READ_FRAMEBUFFER, from.frameBufferId);
		GlStateManager._glBindFramebuffer(GL30C.GL_DRAW_FRAMEBUFFER, screenshot.frameBufferId);
		GlStateManager._glBlitFrameBuffer(0, 0, from.width, from.height, 0, 0, screenshot.width, screenshot.height,
				GL11C.GL_COLOR_BUFFER_BIT, GL11C.GL_NEAREST);
		from.bindWrite(false);
	}

	/** The player leaves a world or a server. */
	public static void onLeave() {
		var current = currentPlace();
		if (current == null && screenshotPlace == null) {
			return;
		}
		place = current != null ? current : screenshotPlace;
		isLoaded = true;
		isStoredPictureBroken = false;
		var picture = isScreenshotOfPlace() ? Screenshot.takeScreenshot(screenshot) : null;
		if (picture == null) {
			freePictures();
		}
		var written = place;
		Util.ioPool().execute(() -> write(written, picture));
	}

	private static boolean isScreenshotOfPlace() {
		return screenshot != null && place != null && place.equals(screenshotPlace);
	}

	private static void freePictures() {
		if (screenshot != null) {
			screenshot.destroyBuffers();
			screenshot = null;
		}
		if (storedPicture != null) {
			storedPicture.close();
			storedPicture = null;
		}
	}

	/** @param picture null if there is none. Is closed afterwards */
	private static void write(Place place, NativeImage picture) {
		try (picture) {
			Files.createDirectories(FOLDER);
			var text = new Properties();
			text.setProperty("server", Boolean.toString(place.isServer));
			text.setProperty("address", place.address);
			text.setProperty("name", place.name);
			try (var writer = Files.newBufferedWriter(PLACE_FILE)) {
				text.store(writer, null);
			}
			if (picture == null) {
				Files.deleteIfExists(PICTURE_FILE);
			} else {
				picture.writeToFile(PICTURE_FILE);
			}
		} catch (IOException failure) {
			LOG.warn("Cannot remember the last place", failure);
		}
	}

	/** @return a texture with its first row at the bottom, or 0 */
	static int picture() {
		if (isScreenshotOfPlace()) {
			return screenshot.getColorTextureId();
		}
		if (storedPicture == null && !isStoredPictureBroken && load() != null && Files.exists(PICTURE_FILE)) {
			loadPicture();
		}
		return storedPicture == null ? 0 : storedPicture.getId();
	}

	private static void loadPicture() {
		try (var stream = Files.newInputStream(PICTURE_FILE)) {
			var image = NativeImage.read(stream);
			image.flipY();
			storedPicture = new DynamicTexture(image);
			storedPicture.setFilter(true, false);
		} catch (IOException broken) {
			LOG.warn("Cannot read {}", PICTURE_FILE, broken);
			isStoredPictureBroken = true;
		}
	}

	/** @return null if there is no way back, for example because the world was deleted */
	static String name() {
		var last = load();
		if (last == null) {
			return null;
		}
		if (last.isServer) {
			return last.name.isBlank() || Words.containsAddress(last.name, last.address) ? Words.of("title.server") : last.name;
		}
		return Minecraft.getInstance().getLevelSource().levelExists(last.address) ? last.name : null;
	}

	/** @param from the screen to return to if it does not work */
	static void rejoin(Screen from) {
		var game = Minecraft.getInstance();
		var last = load();
		if (last.isServer) {
			// The list knows whether the player accepted the resource pack
			var servers = new ServerList(game);
			servers.load();
			var known = servers.get(last.address);
			var server = known != null ? known : new ServerData(last.name, last.address, ServerData.Type.OTHER);
			ConnectScreen.startConnecting(from, game, ServerAddress.parseString(last.address), server, false, null);
		} else {
			game.createWorldOpenFlows().openWorld(last.address, () -> game.setScreen(from));
		}
	}
}
