package de.raindancer118.damascium.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

/** The first thing on screen: steel that is forged into a pattern while the game loads. */
public final class LoadingView {
	public static final float FADE_SECONDS = 0.15F;
	private static final float MARK = 132;
	private static final float BAR = 240;
	private final SteelForge forge;

	public LoadingView() {
		this(new SteelForge());
	}

	LoadingView(SteelForge forge) {
		this.forge = forge;
	}

	/** Draws the screen that shows through at the end. */
	public static void behind(GuiGraphics graphics, float partialTick) {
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
		draw(graphics, total == 0 ? 0 : done / (float) total,
				total == 0 ? Words.of("loading.shaders") : Words.of("loading.shaderCount", done, total), 1);
	}

	private void draw(GuiGraphics graphics, float progress, String label, float opacity) {
		var canvas = new Canvas(graphics);
		forge.progress(progress);
		canvas.steel(forge, opacity);
		float middle = canvas.width / 2;
		float top = canvas.height / 2 - MARK / 2 - 16;
		canvas.mark(middle - MARK / 2, top, MARK, Palette.fade(0xFFFFFFFF, opacity));
		float y = top + MARK + 40;
		canvas.box(middle - BAR / 2, y, BAR, 3, 1.5F, Palette.fade(Palette.LINE, opacity));
		canvas.box(middle - BAR / 2, y, Math.max(3, BAR * progress), 3, 1.5F,
				Palette.fade(progress < 1 ? Palette.EMBER : Palette.STEEL, opacity));
		if (!label.isEmpty()) {
			// The pattern behind it would run through the letters
			float room = canvas.width(label, 14, FontRaster.TEXT) + 24;
			canvas.box(middle - room / 2, y + 14, room, 28, 6, Palette.fade(Palette.GROUND, opacity));
		}
		canvas.centered(label, middle, y + 33, 14, FontRaster.TEXT, Palette.fade(Palette.TEXT_SOFT, opacity));
		canvas.settle();
	}
}
