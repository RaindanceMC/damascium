package de.raindancer118.damascium.duel;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.PauseScreen;

/**
 * -Dduel.upheaval=true: the window gets another size and its old one back, then the picture of the game is made anew, and then all resources
 * are loaded again. Takes a picture after each of them, everything has to be drawn as before.
 */
final class Upheaval {
	static final boolean IS_WANTED = Boolean.getBoolean("duel.upheaval");
	private static final double SECONDS_TO_SETTLE = 0.5;

	private Upheaval() {}

	/** @param picture the name of the one that was taken before */
	static void plan(String picture) {
		var window = Minecraft.getInstance().getWindow();
		int width = window.getWidth();
		int height = window.getHeight();
		// Odd numbers, because many shaders halve the size again and again
		resize(width * 2 / 3 | 1, height * 3 / 4 | 1, picture + "-small");
		resize(width, height, picture + "-resized");
		renew(picture + "-renewed");
		Steps.add(() -> {
			var loading = Minecraft.getInstance().reloadResourcePacks();
			WorldClock.awaitWish(loading::isDone);
		});
		Steps.add(() -> {
			System.out.println("DUEL loaded everything again " + WorldClock.fulfilled());
			Output.screenshot(picture + "-reloaded");
		});
	}

	/** As if the player had chosen another GUI scale. What the menu has left in the old depth must not hide anything after that. */
	private static void renew(String picture) {
		Steps.add(() -> {
			Minecraft.getInstance().setScreen(new PauseScreen(true));
			Steps.pause(SECONDS_TO_SETTLE);
		});
		Steps.add(() -> {
			Minecraft.getInstance().resizeDisplay();
			Minecraft.getInstance().setScreen(null);
			Steps.pause(SECONDS_TO_SETTLE);
		});
		Steps.add(() -> Output.screenshot(picture));
	}

	private static void resize(int width, int height, String picture) {
		Steps.add(() -> {
			var game = Minecraft.getInstance();
			game.getWindow().setWidth(width);
			game.getWindow().setHeight(height);
			game.resizeDisplay();
			Steps.pause(SECONDS_TO_SETTLE);
		});
		Steps.add(() -> Output.screenshot(picture));
	}
}
