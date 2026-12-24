package de.raindancer118.damascium.bench;

import com.seibel.distanthorizons.api.DhApi;
import de.raindancer118.damascium.Toggles;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.time.Duration;
import jdk.jfr.Recording;
import net.irisshaders.iris.Iris;
import net.irisshaders.iris.uniforms.SystemTimeUniforms;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.BackupConfirmScreen;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.fml.common.Mod;

/**
 * Drives the client without a player: opens a world, runs commands, then measures every variant at every spot in alternating rounds, so
 * clock and temperature drift hits all variants alike.
 */
@Mod("damascium_bench")
public final class Bench {
	private static final String WORLD = System.getProperty("damascium.bench.world", "bench");
	private static final long SEED = Long.getLong("damascium.bench.seed", 942714703183566767L);
	private static final Path OUT = Path.of(System.getProperty("damascium.bench.out", "bench-out"));
	private static final int ROUNDS = Integer.getInteger("damascium.bench.rounds", 3);
	private static final int SECONDS = Integer.getInteger("damascium.bench.seconds", 2);
	private static final int SETTLE = Integer.getInteger("damascium.bench.settle", 20);
	private static final String[] VARIANTS = System.getProperty("damascium.bench.variants", "base").split(";");
	private static final boolean DRIVE = System.getProperty("damascium.bench.out") != null;

	/** Shader time and frame counter stand still while this is set. */
	public static boolean frozen;
	/** Skips parts of the DH pass to see what the rest costs: "discard" drops all triangles, "scissor" all pixels. */
	public static String experiment = "";
	private static long clientTickNanos;
	private static int clientTicks;
	private static Recording profile;
	private static final List<Double> CPU_FRAMES = new ArrayList<>();

	public static void cpuFrame(long nanos) {
		CPU_FRAMES.add(nanos / 1e6);
	}

	public static void clientTick(long nanos) {
		clientTickNanos += nanos;
		clientTicks++;
	}

	/** name x z heightAboveGround|=height yaw pitch. */
	private record Spot(String name, String column, String view) {}

	private record Result(double cpu, double gpu, Map<String, Double> passes, String stats) {}

	private static final Map<String, Result> RESULTS = new LinkedHashMap<>();
	private static final List<Runnable> STEPS = new ArrayList<>();
	private static boolean opened;
	private static boolean planned;
	private static int idleFrames;
	private static long waitUntil;
	private static int waitFrames;
	/** Vertices of all LODs in view, and how many there were once the spot had settled. */
	public static long lodVertices;
	private static long allLodVertices;
	private static int usualLodRadius;
	private static int lodRadius;
	private static boolean waitForWorld;
	private static long worldDeadline;
	private static long measureStart;
	private static int measuredFrames;

	public static void afterFrame() {
		var game = Minecraft.getInstance();
		if (!DRIVE || game.getOverlay() != null) {
			return;
		}
		if (!opened) {
			// Some mods put a welcome screen in front of the title screen, so any screen counts as "started".
			if (game.screen != null && ++idleFrames > 60) {
				opened = true;
				System.out.println("BENCH opening from " + game.screen.getClass().getName());
				open(game);
			}
			return;
		}
		if (game.level == null || game.player == null || game.getSingleplayerServer() == null) {
			if (game.screen != null) {
				clickThrough(game.screen);
			}
			return;
		}
		if (!planned) {
			planned = true;
			plan();
		}
		if (game.screen != null) {
			game.setScreen(null);
		}
		measuredFrames++;
		if (waitFrames > 0) {
			waitFrames--;
			return;
		}
		if (System.nanoTime() < waitUntil) {
			return;
		}
		if (waitForWorld) {
			// A shader reload rebuilds every chunk and LOD
			if (System.nanoTime() < worldDeadline && (lodRadius == usualLodRadius && lodVertices < allLodVertices * 0.98
					|| !game.levelRenderer.hasRenderedAllSections())) {
				return;
			}
			if (System.nanoTime() >= worldDeadline) {
				System.out.printf("BENCH world incomplete: %,d of %,d LOD vertices%n", lodVertices, allLodVertices);
			}
			waitForWorld = false;
			// How many LODs a shorter radius should show is not known, so it just gets time
			seconds(lodRadius == usualLodRadius ? 1.5 : 12);
			return;
		}
		if (STEPS.isEmpty()) {
			return;
		}
		STEPS.remove(0).run();
	}

	private static void clickThrough(Screen screen) {
		boolean confirm = screen instanceof BackupConfirmScreen || screen instanceof ConfirmScreen;
		if (confirm || !(screen instanceof TitleScreen)
				&& screen.getClass().getSimpleName().matches(".*(Accessibility|Warning|Experiment|Error).*")) {
			var buttons = screen.children().stream().filter(Button.class::isInstance).map(Button.class::cast).toList();
			System.out.println(
					"BENCH screen " + screen.getClass().getName() + " " + buttons.stream().map(b -> b.getMessage().getString()).toList());
			int pick = screen instanceof BackupConfirmScreen ? Math.min(1, buttons.size() - 1) : 0;
			if (!buttons.isEmpty()) {
				buttons.get(pick).onPress();
			}
		}
	}

	private static void open(Minecraft game) {
		if (game.getLevelSource().levelExists(WORLD)) {
			game.createWorldOpenFlows().openWorld(WORLD, () -> System.out.println("BENCH open cancelled"));
			return;
		}
		var settings = new LevelSettings(WORLD, GameType.SPECTATOR, false, Difficulty.PEACEFUL, true, new GameRules(),
				WorldDataConfiguration.DEFAULT);
		game.createWorldOpenFlows().createFreshLevel(WORLD, settings, new WorldOptions(SEED, true, false),
				WorldPresets::createNormalWorldDimensions, game.screen);
	}

	private static void command(String command) {
		var server = Minecraft.getInstance().getSingleplayerServer();
		server.execute(() -> server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command));
	}

	private static void seconds(double seconds) {
		waitUntil = System.nanoTime() + (long) (seconds * 1e9);
	}

	private static List<String> lines(String property) {
		var file = System.getProperty(property);
		if (file == null) {
			return List.of();
		}
		try {
			return Files.readAllLines(Path.of(file)).stream().map(String::strip).filter(l -> !l.isEmpty() && !l.startsWith("#")).toList();
		} catch (IOException failure) {
			throw new IllegalStateException(failure);
		}
	}

	private static void plan() {
		var game = Minecraft.getInstance();
		STEPS.add(() -> {
			game.options.hideGui = true;
			game.options.pauseOnLostFocus = false;
			game.options.framerateLimit().set(260);
			game.options.enableVsync().set(false);
			for (var line : List.of("gamemode spectator @a", "gamerule doDaylightCycle false", "gamerule doWeatherCycle false",
					"gamerule doMobSpawning false", "gamerule randomTickSpeed 0", "gamerule sendCommandFeedback false",
					"weather clear", "time set 3000", "kill @e[type=!player]")) {
				command(line);
			}
			seconds(2);
		});
		for (var line : lines("damascium.bench.commands")) {
			STEPS.add(() -> {
				if (line.startsWith("wait ")) {
					seconds(Double.parseDouble(line.substring(5)));
				} else if (line.startsWith("factory ") || line.startsWith("assemble ")) {
					var part = line.split(" ");
					var server = Minecraft.getInstance().getSingleplayerServer();
					int x = Integer.parseInt(part[1]);
					int y = Integer.parseInt(part[2]);
					int z = Integer.parseInt(part[3]);
					server.execute(() -> {
						if (part[0].equals("factory")) {
							Factory.build(server, x, y, z);
						} else {
							Factory.assemble(server, x, y, z);
						}
					});
				} else {
					command(line);
				}
			});
		}
		for (var line : lines("damascium.bench.spots")) {
			var parts = line.split("\\s+");
			spot(new Spot(parts[0], parts[1] + " 0 " + parts[2],
					"~ " + (parts[3].startsWith("=") ? parts[3].substring(1) : "~" + parts[3]) + " ~ " + parts[4] + " " + parts[5]));
		}
		STEPS.add(() -> {
			report();
			game.stop();
		});
	}

	private static void spot(Spot spot) {
		STEPS.add(() -> {
			// The ground height is only known once the chunk is there, hence two steps.
			command("execute positioned " + spot.column + " run tp @a ~ 250 ~");
			apply(VARIANTS[0]);
			allLodVertices = 0;
			seconds(6);
		});
		STEPS.add(() -> {
			command("execute positioned " + spot.column + " positioned over motion_blocking run tp @a " + spot.view);
			seconds(SETTLE);
		});
		STEPS.add(() -> allLodVertices = lodVertices);
		for (int round = 0; round < ROUNDS; round++) {
			for (var variant : VARIANTS) {
				STEPS.add(() -> {
					apply(variant);
					waitFrames = 30;
					seconds(1);
					waitForWorld = !variant.contains("nodh");
					worldDeadline = System.nanoTime() + 90_000_000_000L;
				});
				STEPS.add(() -> measure(spot.name + "/" + variant));
			}
		}
		for (var variant : VARIANTS) {
			// The first variant is captured twice: that difference is the noise any other variant is judged against.
			for (int take = 0; take < (variant.equals(VARIANTS[0]) ? 2 : 1); take++) {
				int number = take;
				STEPS.add(() -> {
					apply(variant);
					command("tick freeze");
					frozen = true;
					SystemTimeUniforms.COUNTER.reset();
					waitFrames = 240;
					waitForWorld = !variant.contains("nodh");
					worldDeadline = System.nanoTime() + 90_000_000_000L;
				});
				STEPS.add(() -> waitFrames = 60);
				STEPS.add(() -> {
					shoot(spot.name + "_" + variant.replaceAll("[^A-Za-z0-9]+", "-") + (number == 0 ? "" : "_again"));
					frozen = false;
					command("tick unfreeze");
				});
			}
		}
	}

	private static void apply(String variant) {
		boolean shader = true;
		boolean lods = true;
		var radius = DhApi.Delayed.configs.graphics().chunkRenderDistance();
		if (usualLodRadius == 0) {
			usualLodRadius = radius.getValue();
		}
		lodRadius = usualLodRadius;
		Toggles.lodCulling = true;
		Toggles.lodDeferred = true;
		Toggles.blockEntityCulling = true;
		boolean water = true;
		experiment = "";
		var patches = "";
		for (var flag : variant.split("\\+")) {
			if (flag.startsWith("patch:")) {
				patches = flag.substring(6);
				continue;
			}
			if (flag.matches("dh\\d+")) {
				lodRadius = Integer.parseInt(flag.substring(2));
				continue;
			}
			switch (flag) {
				case "base" -> {
					Toggles.lodCulling = false;
					Toggles.blockEntityCulling = false;
					water = false;
				}
				case "nowater" -> water = false;
				case "cull" -> Toggles.lodDeferred = false;
				case "nodh" -> lods = false;
				case "noshader" -> shader = false;
				case "discard", "scissor" -> experiment = flag;
				case "full" -> {
				}
				default -> throw new IllegalArgumentException("unknown variant " + flag);
			}
		}
		boolean changed = Toggles.lodWater != water || !ShaderLab.active.equals(patches);
		Toggles.lodWater = water;
		ShaderLab.active = patches;
		if (radius.getValue() != lodRadius) {
			radius.setValue(lodRadius);
		}
		// A pack compiled while DH is off lacks the DH uniforms and fails to load, so DH comes back first.
		var rendering = DhApi.Delayed.configs.graphics().renderingEnabled();
		if (rendering.getValue() != lods) {
			rendering.setValue(lods);
		}
		try {
			if (Iris.getIrisConfig().areShadersEnabled() != shader) {
				Iris.toggleShaders(Minecraft.getInstance(), shader);
			} else if (changed && shader) {
				Iris.reload();
			}
		} catch (IOException failure) {
			throw new IllegalStateException(failure);
		}
	}

	private static void measure(String key) {
		if (GpuGuard.busy()) {
			STEPS.add(0, () -> measure(key));
			return;
		}
		// The GPU raises its clock again after a pause
		seconds(0.5);
		STEPS.add(0, () -> start(key));
	}

	private static void start(String key) {
		GpuTimer.reset();
		measureStart = System.nanoTime();
		measuredFrames = 0;
		clientTickNanos = 0;
		clientTicks = 0;
		CPU_FRAMES.clear();
		startProfile();
		seconds(SECONDS);
		STEPS.add(0, () -> {
			if (GpuGuard.disturbedSince(measureStart)) {
				stopProfile(key);
				measure(key);
			} else {
				record(key);
			}
		});
	}

	/** Clocks and temperature drift, so the fastest round of each variant is the one that counts. */
	private static void record(String key) {
		double cpu = (System.nanoTime() - measureStart) / 1e6 / measuredFrames;
		var frames = GpuTimer.frames().stream().sorted().toList();
		double gpu = frames.isEmpty() ? 0 : frames.get(frames.size() / 2) / 1e6;
		var passes = GpuTimer.perFrame();
		var stats = PassStats.collect()
				+ String.format("  cpu: frame %.2f ms, client tick %.2f ms, server tick %.2f ms%n", median(CPU_FRAMES),
						clientTickNanos / 1e6 / Math.max(1, clientTicks),
						Minecraft.getInstance().getSingleplayerServer().getAverageTickTimeNanos() / 1e6);
		stopProfile(key);
		var best = RESULTS.get(key);
		if (best == null || gpu < best.gpu) {
			RESULTS.put(key, new Result(cpu, gpu, new LinkedHashMap<>(passes), stats));
		}
		System.out.printf("BENCH %-28s frame %.2f ms  gpu %.2f ms%n", key, cpu, gpu);
	}

	private static void startProfile() {
		if (Boolean.getBoolean("damascium.bench.profile")) {
			profile = new Recording();
			profile.enable("jdk.ExecutionSample").withPeriod(Duration.ofMillis(5));
			profile.enable("jdk.NativeMethodSample").withPeriod(Duration.ofMillis(5));
			profile.enable("jdk.ObjectAllocationSample").with("throttle", "500/s").withStackTrace();
			profile.start();
		}
	}

	private static void stopProfile(String key) {
		if (profile != null) {
			try {
				profile.stop();
				profile.dump(OUT.resolve(key.replaceAll("[^A-Za-z0-9]+", "-") + ".jfr"));
			} catch (IOException failure) {
				throw new IllegalStateException(failure);
			}
			profile.close();
			profile = null;
		}
	}

	private static double median(List<Double> values) {
		var sorted = values.stream().sorted().toList();
		return sorted.isEmpty() ? 0 : sorted.get(sorted.size() / 2);
	}

	private static void report() {
		var text = new StringBuilder();
		RESULTS.forEach((key, result) -> {
			double frame = result.cpu;
			text.append(String.format("%n## %s%nframe %.2f ms (%.0f FPS), gpu %.2f ms%n", key, frame, 1000 / frame, result.gpu));
			result.passes.entrySet().stream().sorted((a, b) -> Double.compare(b.getValue(), a.getValue())).filter(e -> e.getValue() > 0.02)
					.forEach(e -> text.append(String.format("  %7.2f  %s%n", e.getValue(), e.getKey())));
			text.append(result.stats);
		});
		try {
			Files.createDirectories(OUT);
			Files.writeString(OUT.resolve("report.txt"), text);
		} catch (IOException failure) {
			throw new IllegalStateException(failure);
		}
		System.out.println("BENCH done" + text);
	}

	private static void shoot(String name) {
		try (var image = Screenshot.takeScreenshot(Minecraft.getInstance().getMainRenderTarget())) {
			Files.createDirectories(OUT);
			image.writeToFile(OUT.resolve(name + ".png"));
		} catch (IOException failure) {
			throw new IllegalStateException(failure);
		}
	}
}
