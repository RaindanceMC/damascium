package de.raindancer118.damascium.duel;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;

/**
 * Joins a server instead of a world of one's own: {@code -Dduel.join=127.0.0.1:25599}. Stays until all far terrain has come from there, and
 * takes a picture of it. For a {@link Host} with the scene guest.
 */
final class Joined {
	private static final String ADDRESS = System.getProperty("duel.join", "");
	static final boolean IS_WANTED = !ADDRESS.isEmpty();
	private static final int SETTLE_SECONDS = Integer.getInteger("duel.settle", 20);
	private static final int REPORT_SECONDS = 5;

	private Joined() {}

	static void open(Minecraft game) {
		game.options.renderDistance().set(Integer.getInteger("duel.rd", 8));
		var server = new ServerData("Duel", ADDRESS, ServerData.Type.OTHER);
		ConnectScreen.startConnecting(new TitleScreen(), game, ServerAddress.parseString(ADDRESS), server, false, null);
	}

	static void plan() {
		Steps.add(WorldClock::start);
		for (int second = 0; second < SETTLE_SECONDS; second += REPORT_SECONDS) {
			Steps.add(() -> Steps.pause(REPORT_SECONDS));
			Steps.add(Joined::report);
		}
		Steps.add(WorldClock::awaitHorizon);
		Steps.add(() -> {
			report();
			Minecraft.getInstance().options.hideGui = true;
		});
		Steps.add(() -> Steps.pause(1));
		Steps.add(() -> Output.screenshot("joined"));
	}

	private static void report() {
		var game = Minecraft.getInstance();
		System.out
				.println("DUEL joined %s after %.1f s: %d chunks, %s".formatted(game.getConnection().serverBrand(), WorldClock.sinceStart(),
						game.level.getChunkSource().getLoadedChunksCount(), game.levelRenderer.getSectionStatistics()));
	}
}
