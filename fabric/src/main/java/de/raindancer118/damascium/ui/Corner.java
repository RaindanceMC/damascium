package de.raindancer118.damascium.ui;

import de.raindancer118.damascium.Settings;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

/** Frame rate and coordinates in a corner of the screen. */
public final class Corner {
	private static final int MARGIN = 4;
	private static final int LINE = 11;
	private static final int SHADE = 0x90000000;
	private static final int TEXT = 0xFFFFFFFF;
	private static final long REFRESH = 250_000_000;
	private static final long LONGEST = 5_000_000_000L;
	/** Nanoseconds that the last pictures took, the oldest is overwritten next */
	private static final long[] TIMES = new long[1000];

	private static int count;
	private static long lastPicture;
	private static long lastText;
	private static List<String> lines = List.of();

	private Corner() {
	}

	public static void draw(GuiGraphics graphics) {
		var settings = Settings.get();
		if (settings.frameRate == 0 && !settings.coordinates) {
			return;
		}
		long now = System.nanoTime();
		// Nothing was measured while nobody wanted to see it
		if (now - lastPicture < LONGEST) {
			TIMES[count++ % TIMES.length] = now - lastPicture;
		}
		lastPicture = now;
		var game = Minecraft.getInstance();
		if (game.options.hideGui || game.getDebugOverlay().showDebugScreen() || game.player == null) {
			return;
		}
		if (now - lastText > REFRESH) {
			lastText = now;
			lines = lines(settings, game);
		}
		boolean isRight = settings.corner % 2 == 1;
		int y = settings.corner < 2 ? MARGIN : graphics.guiHeight() - MARGIN - lines.size() * LINE;
		for (var line : lines) {
			int width = game.font.width(line);
			int x = isRight ? graphics.guiWidth() - MARGIN - width : MARGIN;
			if (settings.cornerShade) {
				graphics.fill(x - 2, y - 1, x + width + 1, y + LINE - 1, SHADE);
			}
			graphics.drawString(game.font, line, x, y + 1, TEXT, !settings.cornerShade);
			y += LINE;
		}
	}

	private static List<String> lines(Settings settings, Minecraft game) {
		var found = new ArrayList<String>();
		if (settings.frameRate == 1) {
			found.add(game.getFps() + " FPS");
		} else if (settings.frameRate == 2) {
			found.add(Words.of("corner.slowest", game.getFps(), slowest(TIMES, Math.min(count, TIMES.length))));
		}
		if (settings.coordinates && !game.showOnlyReducedInfo()) {
			var place = game.player.blockPosition();
			found.add(place.getX() + " " + place.getY() + " " + place.getZ());
		}
		return found;
	}

	/** @return the frame rate of the slowest hundredth of the pictures */
	static long slowest(long[] times, int count) {
		if (count == 0) {
			return 0;
		}
		var sorted = Arrays.copyOf(times, count);
		Arrays.sort(sorted);
		return Math.round(1e9 / Math.max(1, sorted[(int) ((count - 1) * 0.99)]));
	}
}
