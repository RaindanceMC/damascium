package de.raindancer118.damascium.ui;

import de.raindancer118.damascium.engine.Engine;
import de.raindancer118.damascium.shading.Preparation;
import de.raindancer118.damascium.shading.Shading;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.LoadingOverlay;
import net.minecraft.client.gui.screens.Overlay;

/**
 * Stands in front of the game while it waits for shaders: at the first start of all, and when the player chooses another pack in a world.
 */
public final class ShaderOverlay extends Overlay {
	/** Whoever has very slow chunks sees them come in. */
	private static final float MOST_SECONDS_FOR_CHUNKS = 3;
	/** Of each frame for shaders. Behind the title nobody notices, and the resources need the same thread. */
	private static final long BESIDE = 4_000_000;
	private static final long ALONE = 25_000_000;
	/** Enough for the driver to be busy, and few enough to be done soon after a world was opened */
	private static final int FEW = 16;

	private static boolean isStarted;
	private static boolean wasThere;
	private final LoadingView view;
	private long ready;
	private long shown;

	private ShaderOverlay(LoadingView view) {
		this.view = view;
	}

	/** Before each frame of the game. While somebody plays, or is about to, nothing is prepared. */
	public static void frameStarts() {
		var game = Minecraft.getInstance();
		if (game.level != null) {
			return;
		}
		if (!isStarted) {
			isStarted = true;
			Engine.introduce();
			Preparation.start();
		}
		long now = System.nanoTime();
		if (game.getSingleplayerServer() == null && !(game.screen instanceof ConnectScreen)) {
			boolean alone = game.getOverlay() instanceof ShaderOverlay;
			Preparation.advance(now + (alone ? ALONE : BESIDE), game.getOverlay() == null ? FEW : Integer.MAX_VALUE);
		}
		var chosen = Preparation.of(Shading.selected());
		if (chosen != null && chosen.stage() == Preparation.Stage.READY) {
			Shading.getReady(now + BESIDE);
		}
	}

	/**
	 * Before each picture of the world.
	 * @return whether there is one, otherwise the pack is not there yet
	 */
	public static boolean isWorldShown() {
		Shading.update();
		var game = Minecraft.getInstance();
		// A resource pack only counts as loaded once its own loading screen has seen the end of it
		if (Shading.isLoading() && game.getOverlay() == null) {
			game.setOverlay(new ShaderOverlay(new LoadingView()));
		}
		return !Shading.isLoading();
	}

	/** Whether there is more to do after the first loading screen */
	public static boolean follows() {
		return !wasThere && Preparation.holdsUp();
	}

	/** @return what comes after a loading screen, null for the game itself */
	public static Overlay next() {
		boolean follows = follows();
		wasThere = true;
		return follows ? new ShaderOverlay(new LoadingView(SteelForge.FINISHED)) : null;
	}

	/** The game goes on for whoever is just joining a world. */
	@Override
	public boolean isPauseScreen() {
		var screen = Minecraft.getInstance().screen;
		return screen == null || screen.isPauseScreen();
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		var game = Minecraft.getInstance();
		if (game.level == null) {
			if (Preparation.holdsUp()) {
				var progress = Preparation.first();
				view.drawShaders(graphics, progress.done(), progress.total());
				return;
			}
		} else if (Shading.isLoading()) {
			ready = shown = 0;
			view.drawShaders(graphics, Shading.done(), Shading.total());
			return;
		}
		long now = System.nanoTime();
		ready = ready == 0 ? now : ready;
		if (shown == 0
				&& (game.level == null || game.levelRenderer.hasRenderedAllSections() || now - ready > MOST_SECONDS_FOR_CHUNKS * 1e9)) {
			shown = now;
		}
		float faded = shown == 0 ? 0 : (now - shown) / 1e9F / LoadingView.FADE_SECONDS;
		if (faded > 0) {
			LoadingView.behind(graphics, partialTick);
		}
		view.draw(graphics, 1, Math.clamp(1 - faded, 0, 1));
		if (faded >= 1) {
			game.setOverlay(null);
		}
	}
}
