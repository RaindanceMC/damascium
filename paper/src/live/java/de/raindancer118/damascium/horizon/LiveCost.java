package de.raindancer118.damascium.horizon;

import static de.raindancer118.damascium.horizon.LivePaper.PORT;
import static de.raindancer118.damascium.horizon.LivePaper.within;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;

/**
 * What our plugin costs a server: {@code LiveCost <folder> <paper.jar> <plugin.jar> [rounds]}. The same world without and with it, one after
 * the other, since only numbers from the same computer can be compared. Nobody should use it for anything else meanwhile.
 */
public final class LiveCost {
	private static final int PLAYERS = 10;
	private static final int SECONDS = 30;
	private static final long SECOND = 1_000_000_000L;
	/** The world reaches so many blocks from the middle in each direction. */
	private static final int REACH = 512;
	/** A command can hold 256 chunks. */
	private static final int PATCH = 256;

	private final String name;
	private final LivePaper server;

	private LiveCost(String name, LivePaper server) {
		this.name = name;
		this.server = server;
	}

	public static void main(String[] arguments) throws Exception {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		var folder = Path.of(arguments[0]);
		var paper = Path.of(arguments[1]);
		var plugin = Path.of(arguments[2]);
		int rounds = arguments.length > 3 ? Integer.parseInt(arguments[3]) : 2;
		// Takes minutes, so it stays for the next time
		var world = folder.resolveSibling("cost-world");
		if (!Files.exists(world)) {
			makeWorld(new LivePaper(folder.resolve("new"), paper, null, false));
			Files.move(folder.resolve("new"), world);
		}
		for (int round = 1; round <= rounds; round++) {
			for (boolean isOurs : new boolean[] {false, true}) {
				var place = folder.resolve((isOurs ? "with-" : "without-") + round);
				copy(world, place);
				var cost = new LiveCost((isOurs ? "with    " : "without ") + round, new LivePaper(place, paper, isOurs ? plugin : null, false));
				try {
					cost.play(isOurs);
				} finally {
					cost.server.stop();
				}
			}
		}
		System.exit(0);
	}

	private static void copy(Path from, Path to) throws IOException {
		try (var all = Files.walk(from)) {
			for (var file : (Iterable<Path>) all::iterator) {
				var target = to.resolve(from.relativize(file).toString());
				if (Files.isDirectory(file)) {
					Files.createDirectories(target);
				} else if (!file.endsWith("session.lock")) {
					Files.copy(file, target);
				}
			}
		}
	}

	private static void makeWorld(LivePaper server) throws Exception {
		if (!server.starts()) {
			throw new IllegalStateException("The server does not start: " + server.log);
		}
		for (int x = -REACH; x < REACH; x += PATCH) {
			for (int z = -REACH; z < REACH; z += PATCH) {
				var area = x + " " + z + " " + (x + PATCH - 1) + " " + (z + PATCH - 1);
				// Only answers once all of them are there
				server.answers("forceload add " + area, "to be force loaded", 120);
				server.answers("forceload remove " + area, "for force loading");
			}
		}
		server.answers("save-all flush", "Saved the game");
		server.stop();
	}

	private interface Scene {
		void play() throws Exception;
	}

	/** Says how busy the server is during it. */
	private void measure(String what, Scene scene) throws Exception {
		long begin = System.nanoTime();
		var before = server.processorTime();
		scene.play();
		double seconds = (System.nanoTime() - begin) / 1e9;
		double busy = server.processorTime().minus(before).toNanos() / 1e9;
		System.out.printf("COST %s %-28s %6.2f s of processor time in %5.1f s, %5.1f %% of a core%n", name, what, busy, seconds, 100 * busy / seconds);
	}

	private void weigh(String when) throws Exception {
		var tool = Path.of(System.getProperty("java.home"), "bin/jcmd").toString();
		var output = new String(new ProcessBuilder(tool, Long.toString(server.process.pid()), "GC.class_histogram").start()
				.getInputStream().readAllBytes());
		long used = output.lines().filter(line -> line.startsWith("Total")).mapToLong(line -> Long.parseLong(line.trim().split(" +")[2])).sum();
		var status = Files.readString(Path.of("/proc", Long.toString(server.process.pid()), "status"));
		long most = status.lines().filter(line -> line.startsWith("VmHWM")).mapToLong(line -> Long.parseLong(line.replaceAll("\\D", ""))).sum();
		System.out.printf("COST %s %-28s %6.1f MB in use, at most %d MB taken from the system%n", name, when, used / 1e6, most / 1024);
	}

	private void play(boolean isOurs) throws Exception {
		if (!server.starts()) {
			throw new IllegalStateException("The server does not start: " + server.log);
		}
		Thread.sleep(SECONDS * 1000);
		weigh("empty");
		measure("nobody there", () -> Thread.sleep(SECONDS * 1000));
		var players = new ArrayList<LivePlayer>();
		try {
			measure("players come in", () -> {
				for (int i = 0; i < PLAYERS; i++) {
					players.add(new LivePlayer("Player" + i, "fabric", PORT));
				}
				within(SECONDS, () -> players.stream().allMatch(player -> player.isPlaying));
				Thread.sleep(SECONDS * 1000);
			});
			weigh("players there");
			measure("players stand around", () -> Thread.sleep(SECONDS * 1000));
			if (isOurs) {
				ask(players);
			}
			measure("a lot changes near them", () -> build(players.getFirst()));
			if (players.stream().anyMatch(player -> player.end != null)) {
				throw new IllegalStateException("Somebody was thrown out: " + players.stream().map(player -> player.end).toList());
			}
		} finally {
			for (var player : players) {
				player.close();
			}
		}
		Thread.sleep(SECONDS * 1000);
		weigh("everybody left");
	}

	private void ask(List<LivePlayer> players) throws Exception {
		var tiles = new ArrayList<Long>();
		for (int level = 4; level >= 0; level--) {
			int side = TileKey.SIDE << level;
			for (int x = -REACH; x < REACH; x += side) {
				for (int z = -REACH; z < REACH; z += side) {
					tiles.add(TileKey.at(level, x, z));
				}
			}
		}
		measure("all land for the first time", () -> {
			boolean isAll = askUntilThere(players, tiles, 300);
			System.out.println("COST " + name + " " + tiles.size() + " tiles for each, " + (isAll ? "all there" : "NOT ALL THERE: "
					+ players.stream().map(player -> tiles.stream().filter(tile -> isMissing(player, tile)).map(tile -> describe(tile) + (player.answers.containsKey(tile) ? " empty" : " never answered")).toList()).toList()));
		});
		weigh("all land sent");
		measure("nothing new", () -> {
			for (int second = 0; second < SECONDS; second++) {
				for (var player : players) {
					player.ask(tiles.subList(second * 8 % 256, second * 8 % 256 + 32).stream().mapToLong(Long::longValue).toArray());
				}
				Thread.sleep(1000);
			}
		});
	}

	private static String describe(long tile) {
		return TileKey.level(tile) + ":" + TileKey.x(tile) + "," + TileKey.z(tile);
	}

	private static boolean isMissing(LivePlayer player, long tile) {
		var answer = player.answers.get(tile);
		return answer == null || answer.columns() == null;
	}

	/** Like Damascium: never for more than 64 tiles at once, and only a second later again for one that was not there yet. */
	private static boolean askUntilThere(List<LivePlayer> players, List<Long> tiles, int seconds) throws Exception {
		var asked = new HashMap<LivePlayer, Map<Long, Long>>();
		for (long end = System.nanoTime() + seconds * SECOND; System.nanoTime() < end; Thread.sleep(50)) {
			boolean isAll = true;
			for (var player : players) {
				var times = asked.computeIfAbsent(player, any -> new HashMap<>());
				long now = System.nanoTime();
				long onTheirWay = times.entrySet().stream().filter(tile -> isAwaited(player, tile.getKey(), tile.getValue())).count();
				var next = tiles.stream().filter(tile -> isMissing(player, tile))
						.filter(tile -> !times.containsKey(tile) || !isAwaited(player, tile, times.get(tile)) && now - times.get(tile) > SECOND)
						.limit(Math.min(TileMessage.Question.MOST, 2 * TileMessage.Question.MOST - onTheirWay)).toList();
				isAll &= next.isEmpty() && onTheirWay == 0 && tiles.stream().noneMatch(tile -> isMissing(player, tile));
				if (!next.isEmpty()) {
					next.forEach(tile -> times.put(tile, now));
					player.ask(next.stream().mapToLong(Long::longValue).toArray());
				}
			}
			if (isAll) {
				return true;
			}
		}
		return false;
	}

	private static boolean isAwaited(LivePlayer player, long tile, long time) {
		return player.answerTimes.getOrDefault(tile, 0L) < time;
	}

	/** Big packets that all of them get. */
	private void build(LivePlayer near) throws Exception {
		int x = (int) Math.floor(near.x) >> 4 << 4;
		int z = (int) Math.floor(near.z) >> 4 << 4;
		for (int i = 0; i < SECONDS * 5; i++) {
			server.tell("fill %d 200 %d %d 215 %d %s".formatted(x, z, x + 31, z + 31, i % 2 == 0 ? "minecraft:stone" : "minecraft:oak_planks"));
			Thread.sleep(200);
		}
	}
}
