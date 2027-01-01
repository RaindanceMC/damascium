package de.raindancer118.damascium.horizon;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.regex.Pattern;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;

/**
 * Starts a server with Paper and our jar, and sends players there: {@code LiveServer <folder> <paper.jar> <plugin.jar>}. Only listens to this
 * computer, and the folder should be a new one. The last line tells how it went.
 */
public final class LiveServer {
	private static final int PORT = Integer.getInteger("port", 25597);
	private static final Pattern FAILURE = Pattern.compile("^\\[[0-9:]+ (ERROR|FATAL)\\]|Exception|/(ERROR|FATAL)\\]|Could not|\\[Damascium.*WARN");
	private static final String GOLD = "minecraft:gold_block";
	/** Nobody looks for changes before everything is stored, which happens once a minute. */
	private static final int UNTIL_STORED = 90;

	private final List<String> log = new CopyOnWriteArrayList<>();
	private final List<String> failures = new ArrayList<>();
	private final Process server;
	private int checks;

	private LiveServer(Path folder, Path paper, Path plugin) throws IOException {
		Files.createDirectories(folder.resolve("plugins"));
		Files.copy(plugin, folder.resolve("plugins/damascium.jar"));
		Files.writeString(folder.resolve("eula.txt"), "eula=true\n");
		Files.writeString(folder.resolve("server.properties"), """
				online-mode=false
				server-ip=127.0.0.1
				server-port=%d
				level-seed=118
				view-distance=6
				simulation-distance=4
				spawn-protection=0
				gamemode=creative
				white-list=false
				enforce-whitelist=false
				enforce-secure-profile=false
				""".formatted(PORT));
		server = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin/java").toString(), "-Xmx2G", "-Ddamascium.fresh=3",
				"-jar", paper.toAbsolutePath().toString(), "nogui").directory(folder.toFile()).redirectErrorStream(true).start();
		Thread.ofPlatform().daemon().start(() -> new BufferedReader(new InputStreamReader(server.getInputStream())).lines().forEach(line -> {
			log.add(line);
			System.out.println("  " + line);
		}));
	}

	public static void main(String[] arguments) throws Exception {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		var live = new LiveServer(Path.of(arguments[0]), Path.of(arguments[1]), Path.of(arguments[2]));
		try {
			live.play();
		} catch (Exception failure) {
			live.check(false, "goes on to the end: " + failure);
		} finally {
			live.stop();
		}
		System.out.println("DAMASCIUM-PAPER-RESULT: " + (live.failures.isEmpty() ? "ALL " + live.checks + " CHECKS PASSED"
				: live.failures.size() + " OF " + live.checks + " FAILED: " + live.failures));
		System.exit(live.failures.isEmpty() ? 0 : 1);
	}

	private void check(boolean isRight, String what) {
		checks++;
		System.out.println((isRight ? "PASSED " : "FAILED ") + what);
		if (!isRight) {
			failures.add(what);
		}
	}

	private boolean within(int seconds, BooleanSupplier condition) throws InterruptedException {
		for (long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(seconds); System.nanoTime() < end; Thread.sleep(50)) {
			if (condition.getAsBoolean()) {
				return true;
			}
		}
		return condition.getAsBoolean();
	}

	private void tell(String command) throws IOException {
		server.getOutputStream().write((command + "\n").getBytes());
		server.getOutputStream().flush();
	}

	/** @return whether the console says so after the command */
	private boolean answers(String command, String expected) throws IOException, InterruptedException {
		int before = log.size();
		tell(command);
		return within(20, () -> log.subList(before, log.size()).stream().anyMatch(line -> line.contains(expected)));
	}

	private interface Wish {
		boolean isFulfilled(TileMessage.Answer answer);
	}

	/** Asks again and again, as Damascium does. */
	private boolean sees(LivePlayer player, long tile, int seconds, Wish wish) throws Exception {
		for (long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(seconds); System.nanoTime() < end; Thread.sleep(500)) {
			player.ask(tile);
			if (player.answers.containsKey(tile) && wish.isFulfilled(player.answers.get(tile))) {
				return true;
			}
		}
		return false;
	}

	private static boolean shows(TileMessage.Answer answer, String block) {
		return answer.columns() != null && answer.columns().looks().stream().anyMatch(look -> look.startsWith(block));
	}

	private void play() throws Exception {
		check(within(150, () -> log.stream().anyMatch(line -> line.contains("Done ("))), "the server starts");
		check(answers("damascium", "Players with distant land: 0"), "the command is there");
		long tile;
		double x;
		double z;
		try (var plain = new LivePlayer("Plain", "vanilla", PORT); var silent = new LivePlayer("Silent", "fabric", PORT)) {
			check(within(30, () -> plain.isPlaying && silent.isPlaying), "players come in, " + plain.end + ", " + silent.end);
			x = plain.x;
			z = plain.z;
			tile = TileKey.at(0, (int) Math.floor(x), (int) Math.floor(z));
			check(within(25, () -> silent.brands.size() >= 3), "who does not ask gets the usual name back");
			check(silent.brands.stream().anyMatch(name -> name.contains("Damascium")), "who has mods is told");
			check(!silent.brands.getLast().contains("Damascium"), "and forgets it: " + silent.brands);
			check(plain.brands.equals(List.of(silent.brands.getFirst())) && !plain.brands.getFirst().contains("Damascium"),
					"who has no mods only hears the usual name: " + plain.brands);
			check(plain.channels.stream().noneMatch(channel -> channel.startsWith("damascium"))
					&& silent.channels.stream().noneMatch(channel -> channel.startsWith("damascium")), "nobody gets tiles without asking");
			check(plain.end == null && silent.end == null, "and both stay");
			check(answers("damascium", "compressed again: ") && log.stream().anyMatch(line -> line.matches(".*compressed again: [1-9].*")),
					"what both get is compressed once");
		}
		check(answers("save-all flush", "Saved the game"), "the world is stored");
		try (var player = new LivePlayer("Asking", "fabric", PORT)) {
			check(within(30, () -> player.isPlaying), "a player with Damascium comes in, " + player.end);
			check(sees(player, tile, 30, answer -> answer.columns() != null && !answer.columns().looks().isEmpty()), "and sees land");
			int version = player.answers.get(tile).version();
			int before = player.received;
			player.ask(tile);
			check(within(5, () -> player.received > before) && player.answers.get(tile).version() == version, "the same land stays the same");

			int goldX = (int) Math.floor(x) >> 4 << 4;
			int goldZ = (int) Math.floor(z) >> 4 << 4;
			check(answers("fill %d 200 %d %d 200 %d %s".formatted(goldX, goldZ, goldX + 15, goldZ + 15, GOLD), "Successfully filled"), "somebody builds");
			tell("save-all flush");
			check(sees(player, tile, UNTIL_STORED, answer -> shows(answer, GOLD)), "what is built can be seen");
			long coarse = TileKey.at(4, goldX, goldZ);
			check(sees(player, coarse, 20, answer -> answer.columns() != null), "from further away as well");

			var there = "execute in minecraft:overworld positioned %d 100 %d run damascium ".formatted(goldX + 8, goldZ + 8);
			check(answers(there + "hide \"my base\" 200", "Hidden from far away"), "a place can be hidden");
			check(sees(player, tile, 40, answer -> answer.columns() != null && answer.columns().looks().isEmpty()), "then nobody sees it any more");
			check(answers(there + "hidden", "my base, 200 blocks"), "the list has it");
			check(answers(there + "unhide \"my base\"", "can be seen from far away again"), "it comes back");
			check(sees(player, tile, 40, answer -> shows(answer, GOLD)), "for everybody");

			player.askNonsense();
			check(!within(3, () -> player.end != null), "nonsense throws nobody out, " + player.end);
			check(player.brands.getLast().contains("Damascium"), "who asks keeps the name");
			check(answers("damascium reload", "read again"), "settings can be read again");
			check(answers("damascium", "Players with distant land: 1"), "the command knows who asks");
		}
	}

	private void stop() throws Exception {
		server.toHandle().info().totalCpuDuration().ifPresent(time -> System.out.println("The server took " + time + " of processor time"));
		tell("stop");
		check(server.waitFor(60, TimeUnit.SECONDS), "the server stops");
		server.destroyForcibly();
		var wrong = log.stream().filter(line -> FAILURE.matcher(line).find()).toList();
		check(wrong.isEmpty(), "nothing in the log: " + wrong);
	}
}
