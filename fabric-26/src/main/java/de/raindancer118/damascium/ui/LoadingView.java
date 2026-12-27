package de.raindancer118.damascium.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** The first thing on screen: steel that is forged into a pattern while the game loads, with the logo and a bar on top. */
public final class LoadingView {
	/** How long the next screen takes to show through completely. */
	public static final float FADE_SECONDS = 0.15F;
	private static final float LOGO_SIZE = 132;
	private static final float BAR_WIDTH = 240;
	private static final float BAR_HEIGHT = 4;
	private static final int WHITE = 0xFFFFFFFF;
	/** Darker than the lines of the pattern, which run past the bar. */
	private static final int BAR_REST = Palette.mix(Palette.GROUND, Palette.EMBER_COLD, 0.4F);

	private final SteelForge forge;

	public LoadingView() {
		this(new SteelForge());
	}

	LoadingView(SteelForge forge) {
		this.forge = forge;
	}

	/** Draws the screen that shows through at the end. */
	public static void drawNextScreen(GuiGraphicsExtractor graphics) {
		var screen = Minecraft.getInstance().gui.screen();
		if (screen != null) {
			graphics.extractWithoutMouse(() -> screen.extractRenderStateWithTooltipAndSubtitles(graphics));
			graphics.nextStratum();
		}
	}

	/** @param opacity below 1 while the next screen shows through */
	public void draw(GuiGraphicsExtractor graphics, float progress, float opacity) {
		draw(graphics, progress, "", opacity);
	}

	/** @param total 0 as long as it is not known */
	void drawShaders(GuiGraphicsExtractor graphics, int done, int total) {
		if (total == 0) {
			draw(graphics, 0, Words.of("loading.shaders"), 1);
		} else {
			draw(graphics, done / (float) total, Words.of("loading.shaderCount", done, total), 1);
		}
	}

	private void draw(GuiGraphicsExtractor graphics, float progress, String label, float opacity) {
		var canvas = new Canvas(graphics);
		forge.setProgress(progress);
		canvas.steel(forge, opacity);
		float middle = canvas.width / 2;
		float top = canvas.height / 2 - LOGO_SIZE / 2 - 16;
		canvas.mark(middle - LOGO_SIZE / 2, top, LOGO_SIZE, Palette.fade(WHITE, opacity));
		float y = top + LOGO_SIZE + 40;
		canvas.box(middle - BAR_WIDTH / 2, y, BAR_WIDTH, BAR_HEIGHT, BAR_HEIGHT / 2, Palette.fade(BAR_REST, opacity));
		canvas.box(middle - BAR_WIDTH / 2, y, Math.max(BAR_HEIGHT, BAR_WIDTH * progress), BAR_HEIGHT, BAR_HEIGHT / 2,
				Palette.fade(Palette.EMBER_FRESH, opacity));
		if (!label.isEmpty()) {
			canvas.centered(label, middle, y + 33, 14, FontRaster.TEXT, Palette.fade(WHITE, opacity));
		}
	}
}
