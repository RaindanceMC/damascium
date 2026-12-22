package de.raindancer118.damascium.ui;

import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.engine.Engine;
import de.raindancer118.damascium.shading.Preparation;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Overlay;

/** Prepares shaders between the loading screen and the title. As a screen it is for loading screens that cannot show that themselves, like the one of NeoForge. */
public final class ShaderOverlay extends Overlay {
	private static boolean asked;
	private static boolean working;
	private static Preparation preparation;
	private final LoadingView view = new LoadingView();

	private ShaderOverlay() {
	}

	/** To be called when the resources are there. Only the first call starts anything, because loading them again does not change the shaders. @return whether there still is work to do */
	public static boolean prepares() {
		if (!asked) {
			asked = true;
			if (Settings.get().prepareShaders) {
				Engine.introduce();
				preparation = Preparation.start();
			}
		}
		return preparation != null;
	}

	/** Whether {@link #step} has something to do, asked before every frame of the game */
	public static boolean isBusy() {
		return preparation != null && !working;
	}

	/** Does a part of the work, to be called before a frame. @param frame draws one in between */
	public static void step(Runnable frame) {
		working = true;
		try {
			if (!preparation.step(frame)) {
				preparation = null;
			}
		} finally {
			working = false;
		}
	}

	public static void draw(LoadingView view, GuiGraphics graphics) {
		view.drawShaders(graphics, preparation.done(), preparation.total());
	}

	/** @return what comes after the first loading screen, null for the game itself */
	public static Overlay next() {
		return prepares() ? new ShaderOverlay() : null;
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		if (preparation == null) {
			view.draw(graphics, 1, 1);
			Minecraft.getInstance().setOverlay(null);
		} else {
			draw(view, graphics);
		}
	}
}
