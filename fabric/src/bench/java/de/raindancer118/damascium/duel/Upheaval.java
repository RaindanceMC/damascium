package de.raindancer118.damascium.duel;

import net.minecraft.client.Minecraft;

/**
 * -Dduel.upheaval=true: the window gets another size and its old one back, and then all resources are loaded again. Takes a picture after
 * each of them, everything has to be drawn as before.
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
		Steps.add(() -> {
			var loading = Minecraft.getInstance().reloadResourcePacks();
			WorldClock.awaitWish(loading::isDone);
		});
		Steps.add(() -> {
			System.out.println("DUEL loaded everything again " + WorldClock.fulfilled());
			Output.screenshot(picture + "-reloaded");
		});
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
