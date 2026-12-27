package de.raindancer118.damascium.duel;

import com.sun.management.OperatingSystemMXBean;
import de.raindancer118.damascium.duel.check.Checks;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.management.ManagementFactory;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import javax.management.JMException;
import javax.management.ObjectName;
import net.minecraft.SharedConstants;
import net.minecraft.SystemReport;
import net.minecraft.commands.CommandSource;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.BuiltinStructureSets;
import net.minecraft.world.level.levelgen.structure.placement.ConcentricRingsStructurePlacement;
import net.minecraft.world.level.levelgen.structure.structures.StrongholdPieces;

/**
 * A server without a screen under load, with players that come in over the network: tools/host.sh. {@code -Dduel.host=farm:4,crowd:50}
 * plays these scenes with so many players each, measures how long the ticks take and stops the server.
 */
public final class Host {
	private static final String SCENES = System.getProperty("duel.host", "");
	private static final int SECONDS = Integer.getInteger("duel.seconds", 30);
	private static final int SETTLE = Integer.getInteger("duel.settle", 15);
	/** For the players that fly away, slower while the world is prepared for them. */
	private static final double HASTE = Double.parseDouble(System.getProperty("duel.haste", "1"));
	private static final String BOTS = System.getProperty("duel.bots", "Bots.java");
	private static final OperatingSystemMXBean PROCESS = (OperatingSystemMXBean) ManagementFactory.getOperatingSystemMXBean();

	private static final Deque<Step> STEPS = new ArrayDeque<>();
	private static boolean isPlanned;
	private static long tickStart;
	private static long[] ticks = new long[1 << 12];
	private static int tickCount;
	private static long measuredSince;
	private static long processTime;
	private static long collected;
	private static CpuTimes threadTimes;
	private static Process bots;

	private Host() {}

	/** Runs after each tick until it says that it is done. */
	private interface Step {
		boolean isDone(MinecraftServer server) throws IOException;
	}

	public static void beginTick() {
		tickStart = System.nanoTime();
	}

	public static void endTick(MinecraftServer server) {
		long took = System.nanoTime() - tickStart;
		if (SCENES.isEmpty()) {
			return;
		}
		if (tickCount == ticks.length) {
			ticks = Arrays.copyOf(ticks, 2 * tickCount);
		}
		ticks[tickCount++] = took;
		if (!isPlanned) {
			isPlanned = true;
			// Otherwise threads carry the name of what they do right now, and their time cannot be told apart
			SharedConstants.IS_RUNNING_IN_IDE = false;
			System.out.println("DUEL %-22s %.1f s after the start of Java".formatted("ready",
					ManagementFactory.getRuntimeMXBean().getUptime() / 1e3));
			plan(server);
		}
		try {
			if (!STEPS.isEmpty() && STEPS.getFirst().isDone(server)) {
				STEPS.removeFirst();
			}
		} catch (IOException | RuntimeException problem) {
			System.out.println("DUEL FAILED " + problem);
			problem.printStackTrace();
			STEPS.clear();
			server.halt(false);
		}
	}

	private static void plan(MinecraftServer server) {
		// Always the same night, with monsters
		once(now -> List
				.of("gamerule doDaylightCycle false", "gamerule doWeatherCycle false", "gamerule spawnRadius 0", "time set 18000",
						"weather clear", "difficulty hard")
				.forEach(line -> command(now, line)));
		for (var scene : SCENES.split(",")) {
			var parts = scene.split(":");
			if (parts[0].equals("horizon")) {
				lookFar(Integer.parseInt(parts[1]));
				continue;
			}
			if (parts[0].equals("strongholds")) {
				once(Host::findStrongholds);
				continue;
			}
			if (parts[0].equals("guest")) {
				await(Place.of("guest"));
				continue;
			}
			play(parts[0], Integer.parseInt(parts[1]), server.getPlayerList().getViewDistance(), server.getPort());
		}
		once(now -> {
			Checks.print();
			Output.report(now.fillSystemReport(new SystemReport()));
			End.tell();
			now.halt(false);
		});
	}

	/** Where a scene is, how fast its players are, and whether they fly away from there. */
	private record Place(int x, int y, int z, double speed, boolean isFlying) {
		static Place of(String scene) {
			return switch (scene) {
				// Nobody was here before
				case "pioneers" -> new Place(20_000, 200, 20_000, .5 * HASTE, true);
				// Along the ways that tools/host.sh prepared
				case "spread" -> new Place(0, 200, 0, .6 * HASTE, true);
				default -> new Place(1300, Stage.HEIGHT + 1, 1000, .2, false);
			};
		}
	}

	private static void play(String scene, int players, int view, int port) {
		var place = Place.of(scene);
		var key = scene + "/" + players;
		build(scene, place);
		if (players > 0) {
			letIn(scene, players, place, view, port);
		}
		measure(scene, key);
		sendHome(scene, key);
		once(server -> {
			System.gc();
			System.out.println("DUEL %-22s heap %d MB, process %s".formatted(key, usedHeap(), resident()));
			command(server, "kill @e[type=!player]");
			command(server, "forceload remove all");
		});
	}

	private static void build(String scene, Place place) {
		// Without commands of its own a scene still needs something to stand on
		var stage = Stage.commands(place.isFlying ? "" : scene.equals("farm") ? "farm" : "players", place.x, place.z - 14);
		if (!stage.isEmpty()) {
			once(server -> command(server, stage.getFirst()));
			STEPS.add(server -> isLoaded(server, place.x, place.z - 14));
			once(server -> stage.stream().skip(1).forEach(line -> command(server, line)));
		}
	}

	/** Another process plays all of them. */
	private static void letIn(String scene, int players, Place place, int view, int port) {
		once(server -> bots = new ProcessBuilder(ProcessHandle.current().info().command().orElse("java"), BOTS, "" + port, "" + players,
				place.isFlying ? "fly" : "circle", "" + place.speed, "" + view).redirectOutput(output(scene).toFile())
				.redirectErrorStream(true).start());
		STEPS.add(server -> {
			if (!bots.isAlive()) {
				throw new IOException("The players ended: " + Files.readString(output(scene)));
			}
			return server.getPlayerList().getPlayerCount() == players;
		});
		once(server -> seat(server.getPlayerList().getPlayers(), place));
	}

	private static void measure(String scene, String key) {
		pause(SETTLE);
		once(server -> say("go"));
		pause(3);
		once(server -> {
			say("measure");
			measure();
		});
		pause(SECONDS);
		once(server -> {
			finish(key, scene);
			if (scene.equals("alone")) {
				weigh(server, key);
			}
		});
	}

	/** The players say what they saw before they go. */
	private static void sendHome(String scene, String key) {
		once(server -> {
			if (bots != null) {
				bots.getOutputStream().close();
			}
		});
		STEPS.add(server -> bots == null || !bots.isAlive());
		once(server -> {
			if (bots != null) {
				for (var line : Files.readAllLines(output(scene))) {
					System.out.println("DUEL %-22s %s".formatted(key, line));
				}
				bots = null;
			}
		});
		STEPS.add(server -> server.getPlayerList().getPlayerCount() == 0);
	}

	/** Distant Horizons builds far terrain where nobody has been, as fast as it can. */
	private static void lookFar(int chunks) {
		once(server -> command(server, "dh pregen start minecraft:overworld 40000 40000 " + chunks));
		pause(SETTLE);
		once(server -> {
			ask(server, "dh pregen status");
			measure();
		});
		pause(SECONDS);
		once(server -> {
			finish("horizon/" + chunks, "horizon");
			ask(server, "dh pregen status");
			command(server, "dh pregen stop");
		});
	}

	/** Searches for all of them several times, as every new world does. Two fighters with the same seed have to find the same places. */
	private static void findStrongholds(MinecraftServer server) {
		var level = server.overworld();
		var biomes = level.getChunkSource().getGenerator().getBiomeSource();
		var random = level.getChunkSource().randomState();
		var sets = server.registryAccess().lookupOrThrow(Registries.STRUCTURE_SET);
		var placement = (ConcentricRingsStructurePlacement) sets.getOrThrow(BuiltinStructureSets.STRONGHOLDS).value().placement();
		for (int round = 0; round < 5; round++) {
			long start = System.nanoTime();
			long before = PROCESS.getProcessCpuTime();
			var found = ChunkGeneratorStructureState.createForNormal(random, level.getSeed(), biomes, sets).getRingPositionsFor(placement);
			System.out.println("DUEL strongholds: %d after %.0f ms, cpu %.0f ms".formatted(found.size(), (System.nanoTime() - start) / 1e6,
					(PROCESS.getProcessCpuTime() - before) / 1e6));
			if (round == 0) {
				System.out.println("DUEL strongholds at "
						+ found.stream().map(chunk -> chunk.getMiddleBlockX() + " " + chunk.getMiddleBlockZ())
								.collect(Collectors.joining(", ")));
				tellPortal(level, found.getFirst());
			}
		}
	}

	/** A place to go to and see that there really is one. */
	private static void tellPortal(ServerLevel level, ChunkPos stronghold) {
		level.getChunk(stronghold.x, stronghold.z, ChunkStatus.STRUCTURE_STARTS).getAllStarts().values().stream()
				.flatMap(start -> start.getPieces().stream()).filter(StrongholdPieces.PortalRoom.class::isInstance)
				.forEach(room -> System.out.println("DUEL portal room of the first one: " + room.getBoundingBox()));
	}

	/** Somebody comes from another launch, see {@link Joined}, looks at the land and leaves again. */
	private static void await(Place place) {
		System.out.println("DUEL waits for a guest");
		STEPS.add(server -> server.getPlayerList().getPlayerCount() > 0);
		once(server -> {
			var players = server.getPlayerList();
			players.getPlayers().forEach(guest -> players.op(guest.getGameProfile()));
			command(server, "gamemode spectator @a");
			command(server, "tp @a " + place.x + " " + place.y + " " + place.z + " 135 8");
		});
		STEPS.add(server -> server.getPlayerList().getPlayerCount() == 0);
	}

	private static void seat(List<ServerPlayer> players, Place place) {
		for (int i = 0; i < players.size(); i++) {
			var player = players.get(i);
			// The names say who is who, they come in any order
			int index = Integer.parseInt(player.getGameProfile().getName().substring(3));
			double x = place.x;
			double z = place.z - 14;
			if (!place.isFlying) {
				x += index % 8 * 3 - 10;
				z += index / 8 * 3 - 10;
			}
			player.teleportTo(player.serverLevel(), x + .5, place.y, z + .5, 0, 0);
		}
	}

	private static void measure() {
		tickCount = 0;
		threadTimes = CpuTimes.now();
		processTime = PROCESS.getProcessCpuTime();
		collected = collected();
		Profile.begin();
		measuredSince = System.nanoTime();
	}

	private static void finish(String key, String scene) {
		report(key);
		Profile.end(Path.of(""), scene);
	}

	private static void report(String key) {
		double seconds = (System.nanoTime() - measuredSince) / 1e9;
		double all = (PROCESS.getProcessCpuTime() - processTime) / 1e6;
		var sorted = Arrays.copyOf(ticks, tickCount);
		Arrays.sort(sorted);
		double mean = Arrays.stream(sorted).average().orElse(0) / 1e6;
		System.out.println(
				"DUEL %-22s tick %.3f ms  p50 %.3f ms  p99 %.3f ms  worst %.1f ms  %.2f tps | cpu %.3f ms per tick, collecting garbage %d ms"
						.formatted(key, mean, at(sorted, .5), at(sorted, .99), at(sorted, 1), tickCount / seconds, all / tickCount,
								collected() - collected));
		double perTick = 1e3 / tickCount;
		System.out.println("DUEL %-22s cpu ms per tick: %s".formatted(key,
				CpuTimes.now().since(threadTimes).entrySet().stream().filter(group -> group.getValue() * perTick >= .01)
						.sorted(Map.Entry.<String, Double>comparingByValue().reversed())
						.map(group -> String.format("%s %.2f", group.getKey(), group.getValue() * perTick))
						.collect(Collectors.joining("; "))));
	}

	/** What the loaded chunks take, and which classes take most of it. */
	private static void weigh(MinecraftServer server, String key) {
		System.gc();
		var chunks = server.overworld().getChunkSource();
		System.out.println("DUEL %-22s %d chunks loaded, heap %d MB".formatted(key, chunks.getLoadedChunksCount(), usedHeap()));
		try {
			var histogram = (String) ManagementFactory.getPlatformMBeanServer().invoke(
					new ObjectName("com.sun.management:type=DiagnosticCommand"), "gcClassHistogram", new Object[] {new String[0]},
					new String[] {String[].class.getName()});
			histogram.lines().limit(30).forEach(line -> System.out.println("DUEL " + line));
		} catch (JMException problem) {
			System.out.println("DUEL no histogram: " + problem);
		}
	}

	private static long usedHeap() {
		return ManagementFactory.getMemoryMXBean().getHeapMemoryUsage().getUsed() >> 20;
	}

	private static double at(long[] sorted, double share) {
		return sorted[(int) (share * (sorted.length - 1))] / 1e6;
	}

	private static long collected() {
		return ManagementFactory.getGarbageCollectorMXBeans().stream().mapToLong(collector -> collector.getCollectionTime()).sum();
	}

	private static String resident() {
		try (var lines = Files.lines(Path.of("/proc/self/status"))) {
			return lines.filter(line -> line.startsWith("VmRSS") || line.startsWith("VmHWM")).map(line -> line.replaceAll("\\s+", " "))
					.collect(Collectors.joining(", "));
		} catch (IOException | UncheckedIOException problem) {
			return "unknown";
		}
	}

	private static Path output(String scene) {
		return Path.of("bots-" + scene + ".txt");
	}

	private static void say(String line) throws IOException {
		if (bots != null) {
			bots.getOutputStream().write((line + "\n").getBytes(StandardCharsets.UTF_8));
			bots.getOutputStream().flush();
		}
	}

	private static boolean isLoaded(MinecraftServer server, int x, int z) {
		for (int dx = -32; dx < 32; dx += 16) {
			for (int dz = -32; dz < 32; dz += 16) {
				if (server.overworld().getChunkSource().getChunkNow(x + dx >> 4, z + dz >> 4) == null) {
					return false;
				}
			}
		}
		return true;
	}

	private static void command(MinecraftServer server, String line) {
		server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), line);
	}

	/** A command whose answer matters. */
	private static void ask(MinecraftServer server, String line) {
		server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSource(new CommandSource() {
			@Override
			public void sendSystemMessage(Component answer) {
				System.out.println("DUEL %-22s %s".formatted(line, answer.getString()));
			}

			@Override
			public boolean acceptsSuccess() {
				return true;
			}

			@Override
			public boolean acceptsFailure() {
				return true;
			}

			@Override
			public boolean shouldInformAdmins() {
				return false;
			}
		}), line);
	}

	private interface Action {
		void run(MinecraftServer server) throws IOException;
	}

	private static void once(Action action) {
		STEPS.add(server -> {
			action.run(server);
			return true;
		});
	}

	private static void pause(int seconds) {
		STEPS.add(new Step() {
			private long until;

			@Override
			public boolean isDone(MinecraftServer server) {
				until = until == 0 ? System.nanoTime() + seconds * 1_000_000_000L : until;
				return System.nanoTime() >= until;
			}
		});
	}
}
