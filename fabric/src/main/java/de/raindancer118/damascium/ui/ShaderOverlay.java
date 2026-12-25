package de.raindancer118.damascium.ui;

import de.raindancer118.damascium.engine.Engine;
import de.raindancer118.damascium.shading.Preparation;
import de.raindancer118.damascium.shading.Shading;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.Overlay;

/**
 * Stands in front of the game while it waits for shaders: at the first start of all, and when the player chooses another pack in a world.
 *
 * <p>Also gives {@link Preparation} its time. That compiles packs on the render thread, in small portions between the frames of the menus.
 */
public final class ShaderOverlay extends Overlay {
	/** Whoever has very slow chunks sees them come in. */
	private static final float MAX_CHUNK_WAIT_SECONDS = 3;
	/** Of each frame for shaders. Behind the title nobody notices, and the resources need the same thread. */
	private static final long SHARED_BUDGET_NANOS = 4_000_000;
	/** The same while this overlay is there and nothing else has to be done. */
	private static final long FULL_BUDGET_NANOS = 25_000_000;
	/** Enough for the driver to be busy, and few enough to be done soon after a world was opened. */
	private static final int MAX_PENDING_IN_MENU = 16;

	private static boolean isStarted;
	/** Whether the first loading screen is over. Only right behind that one does the start of the game wait for shaders. */
	private static boolean hadItsTurn;

	private final LoadingView view;
	/** Nanoseconds since when there was nothing to wait for but chunks, or 0. */
	private long readySince;
	/** Nanoseconds since when the game shows through, or 0. */
	private long fadingSince;

	private ShaderOverlay(LoadingView view) {
		this.view = view;
	}

	/** Before each frame of the game. While somebody plays nothing is prepared, and no other shader pack while a world loads. */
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
		// Launchers can start right into a world. That one waits for the overlay in front of it, so the overlay has to get done.
		boolean isWaitedFor = game.getOverlay() instanceof ShaderOverlay;
		boolean isJoining = !isWaitedFor && (game.getSingleplayerServer() != null || game.screen instanceof ConnectScreen);
		if (game.getOverlay() == null || isWaitedFor) {
			// Also while a world loads, because it needs these programs for its first picture
			Engine.prepare(!Shading.selected().isEmpty());
		}
		if (!isJoining) {
			long budget = isWaitedFor ? FULL_BUDGET_NANOS : SHARED_BUDGET_NANOS;
			Preparation.advance(now + budget, game.getOverlay() == null ? MAX_PENDING_IN_MENU : Integer.MAX_VALUE);
		}
		var chosen = Preparation.of(Shading.selected());
		if (chosen != null && chosen.stage() == Preparation.Stage.READY) {
			Shading.getReady(now + SHARED_BUDGET_NANOS);
		}
	}

	/**
	 * Before each picture of the world. Brings the chosen pack up to date, and puts this overlay in front if that takes longer.
	 *
	 * @return whether the world can be drawn, otherwise the pack is not there yet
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

	/** Whether there is more to do after the first loading screen. */
	public static boolean isNeeded() {
		return !hadItsTurn && Preparation.holdsUp();
	}

	/** @return what comes after a loading screen, null for the game itself */
	public static Overlay next() {
		boolean isNeeded = isNeeded();
		hadItsTurn = true;
		return isNeeded ? new ShaderOverlay(new LoadingView(SteelForge.FINISHED)) : null;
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
		if (game.level == null && Preparation.holdsUp()) {
			var progress = Preparation.first();
			view.drawShaders(graphics, progress.done(), progress.total());
			return;
		}
		if (game.level != null && Shading.isLoading()) {
			readySince = fadingSince = 0;
			view.drawShaders(graphics, Shading.done(), Shading.total());
			return;
		}
		long now = System.nanoTime();
		if (readySince == 0) {
			readySince = now;
		}
		if (fadingSince == 0 && isPictureComplete(game, now)) {
			fadingSince = now;
		}
		float faded = fadingSince == 0 ? 0 : (now - fadingSince) / 1e9F / LoadingView.FADE_SECONDS;
		if (faded > 0) {
			LoadingView.drawNextScreen(graphics, partialTick);
		}
		view.draw(graphics, 1, Math.clamp(1 - faded, 0, 1));
		if (faded >= 1) {
			game.setOverlay(null);
		}
	}

	private boolean isPictureComplete(Minecraft game, long now) {
		return game.level == null || game.levelRenderer.hasRenderedAllSections() || now - readySince > MAX_CHUNK_WAIT_SECONDS * 1e9;
	}
}
