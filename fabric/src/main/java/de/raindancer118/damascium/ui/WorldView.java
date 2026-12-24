package de.raindancer118.damascium.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.server.level.progress.StoringChunkProgressListener;
import net.minecraft.world.level.chunk.status.ChunkStatus;

/** Everything between the title screen and the world. The sheet stays, so the way in feels like one screen. */
public final class WorldView {
	static final float SHEET = 340;
	private static final float MARGIN = 40;
	private static final float MAP = SHEET - 2 * MARGIN;
	private static final long COOLING_NANOS = 900_000_000L;
	/** Also shown while the terrain arrives, when its source is gone already. */
	private static StoringChunkProgressListener chunks;
	private static long[] finished = {};
	private static String last = "";

	private WorldView() {
	}

	public static void chunks(StoringChunkProgressListener source) {
		if (chunks != source) {
			chunks = source;
			finished = new long[source.getDiameter() * source.getDiameter()];
		}
	}

	public static void forget() {
		chunks = null;
	}

	/** For the moments in which Minecraft has nothing to say. */
	public static void hold(GuiGraphics graphics) {
		draw(graphics, last);
	}

	public static void draw(GuiGraphics graphics, String text) {
		last = text.isEmpty() ? last : text;
		var message = Words.label(text);
		var canvas = new Canvas(graphics);
		Backdrop.draw(canvas, SHEET);
		var server = Minecraft.getInstance().getSingleplayerServer();
		var title = server != null ? server.getWorldData().getLevelName() : message;
		float y = canvas.height / 2 - (chunks == null ? 0 : MAP / 2);
		canvas.text(canvas.fit(title, MAP, 24, FontRaster.STRONG), MARGIN, y - 24, 24, FontRaster.STRONG, Palette.TEXT);
		if (server != null && !message.isEmpty()) {
			canvas.text(canvas.fit(message, MAP, 14, FontRaster.TEXT), MARGIN, y, 14, FontRaster.TEXT, Palette.TEXT_SOFT);
		}
		if (chunks != null) {
			map(canvas, MARGIN, y + 20);
		}
		canvas.settle();
	}

	private static void map(Canvas canvas, float left, float top) {
		int diameter = chunks.getDiameter();
		float cell = MAP / diameter;
		long now = System.nanoTime();
		for (int z = 0; z < diameter; z++) {
			for (int x = 0; x < diameter; x++) {
				var status = chunks.getStatus(x, z);
				int color = Palette.SURFACE;
				if (status == ChunkStatus.FULL) {
					int index = z * diameter + x;
					if (finished[index] == 0) {
						finished[index] = now;
					}
					color = Palette.mix(Palette.EMBER, Palette.STEEL, (now - finished[index]) / (float) COOLING_NANOS);
				} else if (status != null) {
					color = Palette.mix(Palette.SURFACE, Palette.EMBER, 0.2F + 0.8F * status.getIndex() / ChunkStatus.FULL.getIndex());
				}
				canvas.box(left + x * cell, top + z * cell, cell - 1, cell - 1, 0, color);
			}
		}
	}
}
