package de.raindancer118.damascium.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

/** The first thing on screen: steel that is forged into a pattern while the game loads, with the logo and a bar on top. */
public final class LoadingView {
	/** How long the next screen takes to show through completely. */
	public static final float FADE_SECONDS = 0.15F;
	private static final float LOGO_SIZE = 132;
	private static final float BAR_WIDTH = 240;
	private static final float BAR_HEIGHT = 3;
	/** The pattern has the same colours as the bar and would run through it and through the letters. */
	private static final float PLAIN_WIDTH = 200;
	private static final float PLAIN_HEIGHT = 170;
	private static final float PLAIN_FADE = 170;
	private static final int WHITE = 0xFFFFFFFF;

	private final SteelForge forge;

	public LoadingView() {
		this(new SteelForge());
	}

	LoadingView(SteelForge forge) {
		this.forge = forge;
	}

	/** Draws the screen that shows through at the end. */
	public static void drawNextScreen(GuiGraphics graphics, float partialTick) {
		var screen = Minecraft.getInstance().screen;
		if (screen != null) {
			screen.render(graphics, 0, 0, partialTick);
			graphics.flush();
		}
	}

	/** @param opacity below 1 while the next screen shows through */
	public void draw(GuiGraphics graphics, float progress, float opacity) {
		draw(graphics, progress, "", opacity);
	}

	/** @param total 0 as long as it is not known */
	void drawShaders(GuiGraphics graphics, int done, int total) {
		if (total == 0) {
			draw(graphics, 0, Words.of("loading.shaders"), 1);
		} else {
			draw(graphics, done / (float) total, Words.of("loading.shaderCount", done, total), 1);
		}
	}

	private void draw(GuiGraphics graphics, float progress, String label, float opacity) {
		var canvas = new Canvas(graphics);
		forge.setProgress(progress);
		canvas.steel(forge, PLAIN_WIDTH, PLAIN_HEIGHT, PLAIN_FADE, opacity);
		float middle = canvas.width / 2;
		float top = canvas.height / 2 - LOGO_SIZE / 2 - 16;
		canvas.mark(middle - LOGO_SIZE / 2, top, LOGO_SIZE, Palette.fade(WHITE, opacity));
		float y = top + LOGO_SIZE + 40;
		canvas.box(middle - BAR_WIDTH / 2, y, BAR_WIDTH, BAR_HEIGHT, BAR_HEIGHT / 2, Palette.fade(Palette.EMBER_COLD, opacity));
		canvas.box(middle - BAR_WIDTH / 2, y, Math.max(BAR_HEIGHT, BAR_WIDTH * progress), BAR_HEIGHT, BAR_HEIGHT / 2,
				Palette.fade(Palette.EMBER, opacity));
		canvas.centered(label, middle, y + 33, 14, FontRaster.TEXT, Palette.fade(WHITE, opacity));
		canvas.flushText();
	}
}
