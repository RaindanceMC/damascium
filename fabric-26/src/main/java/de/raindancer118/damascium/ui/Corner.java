package de.raindancer118.damascium.ui;

import de.raindancer118.damascium.Game;
import de.raindancer118.damascium.Settings;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Frame rate and coordinates in a corner of the screen. */
public final class Corner {
	private static final int MARGIN = 4;
	private static final int LINE_HEIGHT = 11;
	private static final int SHADE_COLOR = 0x90000000;
	private static final int TEXT_COLOR = 0xFFFFFFFF;
	private static final long REFRESH_NANOS = 250_000_000;
	/** Whatever takes longer than this was no frame: nothing is measured while nobody wants to see it. */
	private static final long MAX_FRAME_NANOS = 5_000_000_000L;
	/** How long the last frames took. The oldest is overwritten next. */
	private static final long[] FRAME_NANOS = new long[1000];

	private static int frameCount;
	private static long lastFrame;
	private static long lastText;
	private static List<String> lines = List.of();

	private Corner() {}

	/** Called in every frame, also in those without an interface: it measures them as well. */
	public static void draw(GuiGraphicsExtractor graphics) {
		var settings = Settings.get();
		if (settings.frameRate == 0 && !settings.coordinates) {
			return;
		}
		long now = System.nanoTime();
		if (now - lastFrame < MAX_FRAME_NANOS) {
			FRAME_NANOS[frameCount++ % FRAME_NANOS.length] = now - lastFrame;
		}
		lastFrame = now;
		var game = Minecraft.getInstance();
		if (Game.isHudHidden(game) || game.debugEntries.isOverlayVisible() || game.player == null) {
			return;
		}
		if (now - lastText > REFRESH_NANOS) {
			lastText = now;
			lines = lines(settings, game);
		}
		drawLines(graphics, settings, game.font);
	}

	private static void drawLines(GuiGraphicsExtractor graphics, Settings settings, Font font) {
		// 0 and 1 are the upper corners, 1 and 3 the right ones
		boolean isRight = settings.corner % 2 == 1;
		boolean isTop = settings.corner < 2;
		int y = isTop ? MARGIN : graphics.guiHeight() - MARGIN - lines.size() * LINE_HEIGHT;
		for (var line : lines) {
			int width = font.width(line);
			int x = isRight ? graphics.guiWidth() - MARGIN - width : MARGIN;
			if (settings.cornerShade) {
				graphics.fill(x - 2, y - 1, x + width + 1, y + LINE_HEIGHT - 1, SHADE_COLOR);
			}
			graphics.text(font, line, x, y + 1, TEXT_COLOR, !settings.cornerShade);
			y += LINE_HEIGHT;
		}
	}

	private static List<String> lines(Settings settings, Minecraft game) {
		var texts = new ArrayList<String>();
		if (settings.frameRate == 1) {
			texts.add(game.getFps() + " FPS");
		} else if (settings.frameRate == 2) {
			texts.add(Words.of("corner.slowest", game.getFps(), lowRate(FRAME_NANOS, Math.min(frameCount, FRAME_NANOS.length))));
		}
		if (settings.coordinates && !game.showOnlyReducedInfo()) {
			var place = game.player.blockPosition();
			texts.add(place.getX() + " " + place.getY() + " " + place.getZ());
		}
		return texts;
	}

	/** @return the frame rate of the slowest hundredth of the frames */
	static long lowRate(long[] frameNanos, int count) {
		if (count == 0) {
			return 0;
		}
		var sorted = Arrays.copyOf(frameNanos, count);
		Arrays.sort(sorted);
		return Math.round(1e9 / Math.max(1, sorted[(int) ((count - 1) * 0.99)]));
	}
}
