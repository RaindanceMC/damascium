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
		canvas.steel(forge, opacity);
		float middle = canvas.width / 2;
		float top = canvas.height / 2 - LOGO_SIZE / 2 - 16;
		canvas.mark(middle - LOGO_SIZE / 2, top, LOGO_SIZE, Palette.fade(WHITE, opacity));
		float y = top + LOGO_SIZE + 40;
		canvas.box(middle - BAR_WIDTH / 2, y, BAR_WIDTH, BAR_HEIGHT, BAR_HEIGHT / 2, Palette.fade(Palette.LINE, opacity));
		canvas.box(middle - BAR_WIDTH / 2, y, Math.max(BAR_HEIGHT, BAR_WIDTH * progress), BAR_HEIGHT, BAR_HEIGHT / 2,
				Palette.fade(progress < 1 ? Palette.EMBER : Palette.STEEL, opacity));
		if (!label.isEmpty()) {
			// The pattern behind it would run through the letters
			float room = canvas.width(label, 14, FontRaster.TEXT) + 24;
			canvas.box(middle - room / 2, y + 14, room, 28, 6, Palette.fade(Palette.GROUND, opacity));
		}
		canvas.centered(label, middle, y + 33, 14, FontRaster.TEXT, Palette.fade(Palette.TEXT_SOFT, opacity));
		canvas.flushText();
	}
}
