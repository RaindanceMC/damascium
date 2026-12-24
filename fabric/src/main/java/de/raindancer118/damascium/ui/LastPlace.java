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
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.world.level.storage.LevelResource;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL30C;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Where the player was last, with a picture of it. The title screen shows it and leads back there. */
public final class LastPlace {
	private static final Logger LOG = LoggerFactory.getLogger("Damascium");
	private static final Path FOLDER = Platform.configFolder().resolve("damascium");
	private static final Path PLACE = FOLDER.resolve("last-place.properties");
	private static final Path PICTURE = FOLDER.resolve("last-place.png");

	/** @param address of a server, or the folder of a world */
	private record Place(boolean server, String address, String name) {}

	private static Place place;
	private static boolean read;
	/** Taken when the game was paused, on disk only once the player really leaves. */
	private static RenderTarget taken;
	private static Place takenAt;
	private static boolean wanted;
	private static DynamicTexture stored;

	private LastPlace() {}

	private static Place here() {
		if (!Settings.get().titleScreen && !Settings.get().worldScreens) {
			return null;
		}
		var game = Minecraft.getInstance();
		var server = game.getSingleplayerServer();
		if (server != null) {
			return new Place(false, server.getWorldPath(LevelResource.ROOT).normalize().getFileName().toString(),
					server.getWorldData().getLevelName());
		}
		var remote = game.getCurrentServer();
		return remote == null || remote.isRealm() ? null : new Place(true, remote.ip, remote.name);
	}

	private static Place place() {
		if (!read) {
			read = true;
			var stored = new Properties();
			try (var reader = Files.newBufferedReader(PLACE)) {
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
	public static void paused() {
		takenAt = here();
		wanted = takenAt != null;
	}

	/** Called when the world is drawn, but neither hand nor interface. */
	public static void worldDrawn() {
		if (wanted) {
			wanted = false;
			take(Minecraft.getInstance().getMainRenderTarget());
		}
	}

	private static void take(RenderTarget from) {
		if (taken == null || taken.width != from.width || taken.height != from.height) {
			if (taken != null) {
				taken.destroyBuffers();
			}
			taken = new TextureTarget(from.width, from.height, false, Minecraft.ON_OSX);
			taken.setFilterMode(GL11C.GL_LINEAR);
		}
		GlStateManager._glBindFramebuffer(GL30C.GL_READ_FRAMEBUFFER, from.frameBufferId);
		GlStateManager._glBindFramebuffer(GL30C.GL_DRAW_FRAMEBUFFER, taken.frameBufferId);
		GlStateManager._glBlitFrameBuffer(0, 0, from.width, from.height, 0, 0, taken.width, taken.height, GL11C.GL_COLOR_BUFFER_BIT,
				GL11C.GL_NEAREST);
		from.bindWrite(false);
	}

	public static void leaving() {
		var now = here();
		if (now == null && takenAt == null) {
			return;
		}
		place = now != null ? now : takenAt;
		read = true;
		var picture = taken != null && place.equals(takenAt) ? Screenshot.takeScreenshot(taken) : null;
		if (picture == null) {
			forgetPicture();
		}
		var goal = place;
		Util.ioPool().execute(() -> write(goal, picture));
	}

	private static void forgetPicture() {
		if (taken != null) {
			taken.destroyBuffers();
			taken = null;
		}
		if (stored != null) {
			stored.close();
			stored = null;
		}
	}

	private static void write(Place place, NativeImage picture) {
		try (picture) {
			Files.createDirectories(FOLDER);
			var text = new Properties();
			text.setProperty("server", Boolean.toString(place.server));
			text.setProperty("address", place.address);
			text.setProperty("name", place.name);
			try (var writer = Files.newBufferedWriter(PLACE)) {
				text.store(writer, null);
			}
			if (picture == null) {
				Files.deleteIfExists(PICTURE);
			} else {
				picture.writeToFile(PICTURE);
			}
		} catch (IOException failure) {
			LOG.warn("Cannot remember the last place", failure);
		}
	}

	/** @return a texture with its first row at the bottom, or 0 */
	static int picture() {
		if (taken != null && place != null && place.equals(takenAt)) {
			return taken.getColorTextureId();
		}
		if (stored == null && place() != null && Files.exists(PICTURE)) {
			try (var stream = Files.newInputStream(PICTURE)) {
				var image = NativeImage.read(stream);
				image.flipY();
				stored = new DynamicTexture(image);
				stored.setFilter(true, false);
			} catch (IOException broken) {
				LOG.warn("Cannot read {}", PICTURE, broken);
				place = null;
			}
		}
		return stored == null ? 0 : stored.getId();
	}

	/** @return null if there is no way back, for example because the world was deleted */
	static String name() {
		var last = place();
		if (last == null || !last.server && !Minecraft.getInstance().getLevelSource().levelExists(last.address)) {
			return null;
		}
		return last.server && (last.name.isBlank() || Words.tellsAddress(last.name, last.address)) ? Words.of("title.server") : last.name;
	}

	static void goBack(Screen from) {
		var game = Minecraft.getInstance();
		var last = place();
		if (last.server) {
			// The list knows whether the player accepted the resource pack
			var servers = new net.minecraft.client.multiplayer.ServerList(game);
			servers.load();
			var known = servers.get(last.address);
			var server = known != null ? known : new ServerData(last.name, last.address, ServerData.Type.OTHER);
			ConnectScreen.startConnecting(from, game, ServerAddress.parseString(last.address), server, false, null);
		} else {
			game.createWorldOpenFlows().openWorld(last.address, () -> game.setScreen(from));
		}
	}
}
