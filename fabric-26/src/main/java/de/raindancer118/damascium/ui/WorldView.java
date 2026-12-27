package de.raindancer118.damascium.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.server.level.progress.ChunkLoadStatusView;
import net.minecraft.world.level.chunk.status.ChunkStatus;

/**
 * Everything between the title screen and the world. The sheet stays, so the way in feels like one screen.
 *
 * <p>Shows the messages of Minecraft and, as soon as there are any, the chunks around the player: the redder, the further they are. Each
 * lights up in the moment it is done.
 */
public final class WorldView {
	static final float SHEET = 340;
	private static final float MARGIN = 40;
	private static final float MAP_SIZE = SHEET - 2 * MARGIN;
	private static final long COOLING_NANOS = 900_000_000L;

	/** Also shown while the terrain arrives, when its source is gone already. */
	private static ChunkLoadStatusView chunks;
	/** When each chunk was first seen finished, 0 before that. */
	private static long[] finishedAt = {};
	private static String lastText = "";

	private WorldView() {}

	public static void setChunks(ChunkLoadStatusView source) {
		if (chunks != source) {
			chunks = source;
			finishedAt = new long[diameter(source) * diameter(source)];
		}
	}

	private static int diameter(ChunkLoadStatusView source) {
		return 2 * source.radius() + 1;
	}

	public static void clearChunks() {
		chunks = null;
	}

	/** For the moments in which Minecraft has nothing to say. */
	public static void drawAgain(GuiGraphicsExtractor graphics) {
		draw(graphics, lastText);
	}

	public static void draw(GuiGraphicsExtractor graphics, String text) {
		lastText = text.isEmpty() ? lastText : text;
		var message = Words.withoutDots(text);
		var canvas = new Canvas(graphics);
		Backdrop.draw(canvas, SHEET);
		var server = Minecraft.getInstance().getSingleplayerServer();
		var title = server != null ? server.getWorldData().getLevelName() : message;
		float y = canvas.height / 2 - (chunks == null ? 0 : MAP_SIZE / 2);
		canvas.text(canvas.ellipsize(title, MAP_SIZE, 24, FontRaster.STRONG), MARGIN, y - 24, 24, FontRaster.STRONG, Palette.TEXT);
		if (server != null && !message.isEmpty()) {
			canvas.text(canvas.ellipsize(message, MAP_SIZE, 14, FontRaster.TEXT), MARGIN, y, 14, FontRaster.TEXT, Palette.TEXT_SOFT);
		}
		if (chunks != null) {
			drawMap(canvas, MARGIN, y + 20);
		}
	}

	private static void drawMap(Canvas canvas, float left, float top) {
		int diameter = diameter(chunks);
		float cell = MAP_SIZE / diameter;
		long now = System.nanoTime();
		for (int z = 0; z < diameter; z++) {
			for (int x = 0; x < diameter; x++) {
				int color = color(chunks.get(x, z), z * diameter + x, now);
				canvas.box(left + x * cell, top + z * cell, cell - 1, cell - 1, 0, color);
			}
		}
	}

	/** @param status null if nobody has begun with the chunk */
	private static int color(ChunkStatus status, int index, long now) {
		if (status == null) {
			return Palette.SURFACE;
		}
		if (status != ChunkStatus.FULL) {
			return Palette.mix(Palette.SURFACE, Palette.EMBER_COLD, 0.3F + 0.7F * status.getIndex() / ChunkStatus.FULL.getIndex());
		}
		if (finishedAt[index] == 0) {
			finishedAt[index] = now;
		}
		return Palette.mix(Palette.EMBER_FRESH, Palette.EMBER, (now - finishedAt[index]) / (float) COOLING_NANOS);
	}
}
