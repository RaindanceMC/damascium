package de.raindancer118.damascium.duel;

import com.mojang.blaze3d.platform.GlUtil;
import de.raindancer118.damascium.duel.check.Checks;
import de.raindancer118.damascium.engine.Proof;
import de.raindancer118.damascium.shading.Rehearsal;
import de.raindancer118.damascium.shading.Shading;
import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.BooleanSupplier;
import jdk.jfr.Recording;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.AccessibilityOnboardingScreen;
import net.minecraft.client.gui.screens.BackupConfirmScreen;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.ErrorScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.WarningScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

/**
 * Plays the same scenes in the same world, whoever renders them. One launch measures one renderer; tools/duel.sh
 * alternates the launches. Knows nothing about Sodium or Damascium, so neither gets special treatment.
 */
public final class Duel {
	private static final String WORLD = "duel";
	private static final long SEED = Long.getLong("duel.seed", 942714703183566767L);
	private static final Path OUT = Path.of(System.getProperty("duel.out", "duel-out"));
	private static final double SECONDS = Double.parseDouble(System.getProperty("duel.seconds", "3"));
	private static final int ROUNDS = Integer.getInteger("duel.rounds", 2);
	/** Additional seconds at a place before anything is measured. Distant Horizons takes a while to build its world. */
	private static final int SETTLE = Integer.getInteger("duel.settle", 0);
	/** How often to build the whole world anew. The first times are slower, until Java has compiled everything. */
	private static final int REBUILDS = Integer.getInteger("duel.rebuilds", 1);
	private static final String[] DISTANCES = System.getProperty("duel.rd", "8,16,32").split(",");
	/** Damascium only: spins the camera and lets {@link Proof} check every frame. */
	private static final boolean PROOF = System.getProperty("duel.proof") != null;
	private static final boolean PREPARE = Boolean.getBoolean("duel.prepare");
	/** Not asked in {@link Show}, which only loads next to Damascium. */
	private static final boolean SHOW = Boolean.getBoolean("duel.show");

	/** name x z heightAboveGround|=height yaw pitch [flight speed in blocks/s] */
	private record Spot(String name, double x, double z, String height, float yaw, float pitch, double speed) {}

	private static final Deque<Runnable> STEPS = new ArrayDeque<>();
	private static final List<Double> FRAMES = new ArrayList<>();
	/** When each frame ended and how long it took, to find what the slowest ones did in the profile. */
	private static final List<String> PROFILED = new ArrayList<>();
	/** Fingerprints of the last rebuild. */
	private static final List<String> MESHES = new ArrayList<>();
	/** What {@link Causes} says about each of them. */
	private static final List<Integer> WHY = new ArrayList<>();
	private static final List<long[]> PARTS = new ArrayList<>();
	private static final List<Double> CPU = new ArrayList<>();
	private static final List<Double> TICKS = new ArrayList<>();
	/** The frames with a tick in them, twenty per second. */
	private static final List<Double> TICK_FRAMES = new ArrayList<>();
	private static boolean ticked;
	private static long animating;
	private static boolean opened;
	private static boolean planned;
	private static long openedAt;
	private static int idleFrames;
	private static long waitUntil;
	private static boolean waitForWorld;
	private static boolean waitForBreath;
	private static int calmFrames;
	/** Until nothing in view is missing, and until the workers have nothing left to do behind the player either. */
	private static final Stopwatch IN_VIEW = new Stopwatch();
	private static final Stopwatch EVERYTHING = new Stopwatch();
	/** What has to be true as well */
	private static BooleanSupplier awaited = () -> true;
	/** Frames since a rebuild began, and whether to go on until everything is done. */
	private static final List<Double> REBUILDING = new ArrayList<>();
	private static boolean rebuilding;
	private static boolean behindToo;
	private static long worldStart;
	private static long lastReport;
	private static Map<Runner, Long> cpuTimes = Map.of();
	private static long lastFrame;
	private static boolean measuring;
	private static Map<String, Double> threads = Map.of();
	private static long measureStart;
	private static Recording profile;
	private static Spot flying;
	private static boolean turning;
	private static boolean revealing;
	private static float turningFrom;
	private static double flyY;
	private static long flyStart;
	private static final boolean FIRST = Boolean.getBoolean("duel.first");
	private static final double FIRST_SECONDS = 15;
	/** Whether to leave after that and join once more, now that Java has compiled everything */
	private static boolean again = Boolean.getBoolean("duel.again");
	private static String joined = "first";
	/** The server takes a few frames to stop */
	private static boolean leaving;

	private Duel() {}

	public static void clientTick(long nanos) {
		Causes.TICK.happened();
		if (measuring) {
			TICKS.add(nanos / 1e6);
			ticked = true;
		}
	}

	/** Moving textures belong to the tick, too. */
	public static void animated(long nanos) {
		animating += measuring ? nanos : 0;
	}

	public static void cpuFrame(long nanos) {
		if (measuring) {
			CPU.add(nanos / 1e6);
		}
	}

	public static void afterFrame() {
		Loud.listen();
		if (SHOW) {
			Show.afterFrame();
			return;
		}
		var game = Minecraft.getInstance();
		if (game.getOverlay() != null) {
			// A loading screen in the middle of the game is time that somebody waits
			long now = System.nanoTime();
			IN_VIEW.frame(now, true);
			EVERYTHING.frame(now, true);
			if (rebuilding) {
				REBUILDING.add((now - lastFrame) / 1e6);
			}
			lastFrame = now;
			return;
		}
		if (!opened) {
			if (!leaving && game.screen != null && ++idleFrames > 60 && (!Rehearsal.IS_WANTED || Rehearsal.isDone())) {
				opened = true;
				System.out.println("DUEL start " + Costs.sinceLaunch());
				System.out.println("DUEL drawn by " + GlUtil.getRenderer() + ", " + GlUtil.getOpenGLVersion());
				openedAt = System.nanoTime();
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
			System.out.printf("DUEL join %.2f s, since launch %s%n", (System.nanoTime() - openedAt) / 1e9, Costs.sinceLaunch());
			if (FIRST) {
				firstSeconds(game);
			} else {
				plan();
			}
		}
		if (game.screen != null) {
			game.setScreen(null);
		}
		long now = System.nanoTime();
		int why = Causes.take();
		long[] parts = Parts.take();
		if (rebuilding) {
			REBUILDING.add((now - lastFrame) / 1e6);
		}
		Timeline.frame(now, lastFrame);
		if (measuring) {
			FRAMES.add((now - lastFrame) / 1e6);
			WHY.add(why);
			PARTS.add(parts);
			if (ticked) {
				TICK_FRAMES.add((now - lastFrame) / 1e6);
				ticked = false;
			}
			if (profile != null) {
				PROFILED.add(System.currentTimeMillis() + " " + (now - lastFrame) / 1e6);
			}
		}
		lastFrame = now;
		if (flying != null) {
			fly(game, (now - flyStart) / 1e9);
		} else if (turning) {
			game.player.setYRot((float) (turningFrom + 45 * Math.sin((now - flyStart) / 1e9 * 1.3)));
			game.player.yRotO = game.player.getYRot();
		} else if (measuring && PROOF) {
			// Jumps and turns uncover the most. Between them it stands still for a few frames, that takes a shortcut of its own
			game.player.setYRot(game.player.getYRot() + (FRAMES.size() % 40 == 0 ? 137 : FRAMES.size() % 20 < 6 ? 0 : 3));
			game.player.yRotO = game.player.getYRot();
		}
		if (now < waitUntil || revealing && Reveal.afterFrame()) {
			return;
		}
		revealing = false;
		if (waitForBreath && !Breath.isCaught()) {
			return;
		}
		waitForBreath = false;
		if (waitForWorld) {
			// Most only ever say whether everything in view is built
			boolean busy = game.levelRenderer.getSectionStatistics().contains(", busy");
			boolean built = awaited.getAsBoolean() && (Twin.isPack() ? !busy : game.levelRenderer.hasRenderedAllSections());
			IN_VIEW.frame(now, !built);
			EVERYTHING.frame(now, !built || busy);
			built &= !behindToo || !busy;
			calmFrames = built ? calmFrames + 1 : 0;
			if (Boolean.getBoolean("duel.profile") && now - lastReport > 250_000_000) {
				lastReport = now;
				System.out.printf("WAIT %.2f s %s%n", (now - worldStart) / 1e9, game.levelRenderer.getSectionStatistics());
			}
			if (calmFrames < 60 && now - worldStart < 120e9) {
				return;
			}
			waitForWorld = false;
			behindToo = false;
		}
		if (!STEPS.isEmpty()) {
			STEPS.poll().run();
		}
	}

	private static void fly(Minecraft game, double t) {
		double angle = Math.toRadians(flying.yaw);
		double x = flying.x - Math.sin(angle) * flying.speed * t;
		double z = flying.z + Math.cos(angle) * flying.speed * t;
		var player = game.player;
		player.setPos(x, flyY, z);
		player.setOldPosAndRot();
		// Looks around while flying, like a player does
		player.setYRot(flying.yaw + (float) (50 * Math.sin(t * 1.3)));
		player.setXRot(flying.pitch);
		player.yRotO = player.getYRot();
	}

	private static void clickThrough(Screen screen) {
		boolean confirm = screen instanceof BackupConfirmScreen || screen instanceof ConfirmScreen;
		if (confirm || screen instanceof AccessibilityOnboardingScreen || screen instanceof WarningScreen
				|| screen instanceof ErrorScreen) {
			var buttons = screen.children().stream().filter(Button.class::isInstance).map(Button.class::cast).toList();
			int pick = screen instanceof BackupConfirmScreen ? Math.min(1, buttons.size() - 1) : 0;
			if (!buttons.isEmpty()) {
				buttons.get(pick).onPress();
			}
		}
	}

	private static void open(Minecraft game) {
		if (game.getLevelSource().levelExists(WORLD)) {
			game.createWorldOpenFlows().openWorld(WORLD, () -> System.out.println("DUEL open cancelled"));
			return;
		}
		var settings = new LevelSettings(WORLD, GameType.SPECTATOR, false, Difficulty.PEACEFUL, true, new GameRules(),
				WorldDataConfiguration.DEFAULT);
		game.createWorldOpenFlows().createFreshLevel(WORLD, settings, new WorldOptions(SEED, true, false),
				WorldPresets::createNormalWorldDimensions, game.screen);
	}

	static void command(String command) {
		var server = Minecraft.getInstance().getSingleplayerServer();
		server.execute(() -> server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command));
	}

	static void seconds(double seconds) {
		waitUntil = System.nanoTime() + (long) (seconds * 1e9);
	}

	private static List<Spot> spots() {
		try {
			return Files.readAllLines(Path.of(System.getProperty("duel.spots"))).stream().map(String::strip)
					.filter(line -> !line.isEmpty() && !line.startsWith("#")).map(line -> line.split("\\s+"))
					.map(p -> new Spot(p[0], Double.parseDouble(p[1]), Double.parseDouble(p[2]), p[3], Float.parseFloat(p[4]),
							Float.parseFloat(p[5]), p.length > 6 ? Double.parseDouble(p[6]) : 0))
					.toList();
		} catch (IOException failure) {
			throw new IllegalStateException(failure);
		}
	}

	/** A duel against the wrong opponent would go unnoticed otherwise. */
	private static void checkFighter() {
		var fighter = System.getProperty("duel.mod", "damascium");
		var expected = Map.of("damascium", List.of("damascium"), "vanilla", List.<String>of(), "lean", List.of("ferritecore"), "sodium",
				List.of("sodium"), "sodiumextra", List.of("sodium", "sodium-extra"), "iris", List.of("sodium", "iris"), "stack",
				List.of("sodium", "lithium", "ferritecore"), "stackiris", List.of("sodium", "lithium", "ferritecore", "iris"), "nvidium",
				List.of("sodium", "nvidium"), "vulkanmod", List.of("vulkanmod")).get(fighter);
		for (var mod : List.of("damascium", "sodium", "sodium-extra", "iris", "lithium", "ferritecore", "nvidium", "vulkanmod")) {
			// Whoever plays with -Dduel.with wants others beside the fighter
			if (Loader.isLoaded(mod) != expected.contains(mod) && !(Loader.isLoaded(mod) && System.getProperty("duel.with") != null)) {
				throw new IllegalStateException("This is supposed to be the " + fighter + " launch, but " + mod + " says otherwise");
			}
		}
	}

	private static void plan() {
		checkFighter();
		var game = Minecraft.getInstance();
		STEPS.add(() -> {
			game.options.hideGui = !Boolean.getBoolean("duel.hand");
			game.options.pauseOnLostFocus = false;
			game.options.framerateLimit().set(260);
			game.options.enableVsync().set(false);
			for (var line : List.of("gamemode spectator @a", "gamerule doDaylightCycle false", "gamerule doWeatherCycle false",
					"gamerule doMobSpawning false", "gamerule randomTickSpeed 0", "gamerule sendCommandFeedback false",
					"gamerule doFireTick false", "weather clear", "time set " + Integer.getInteger("duel.time", 6000),
					"kill @e[type=!player]")) {
				command(line);
			}
			if (Boolean.getBoolean("duel.meshes")) {
				command("tick freeze");
			}
			seconds(2);
		});
		for (var distance : PREPARE ? new String[] {"32"} : DISTANCES) {
			for (var spot : spots()) {
				play(game, spot, Integer.parseInt(distance));
			}
		}
		if (Swap.TIMES > 0) {
			Swap.plan(STEPS);
		}
		if (Rehearsal.IS_WANTED) {
			rehearse();
		}
		if (Reload.TIMES > 0) {
			Reload.plan(STEPS, OUT);
		}
		STEPS.add(() -> {
			Checks.print();
			End.tell();
			game.stop();
		});
	}

	/** What everybody sees right after joining, when nothing has run before. */
	private static void firstSeconds(Minecraft game) {
		checkFighter();
		game.options.pauseOnLostFocus = false;
		game.options.framerateLimit().set(260);
		game.options.enableVsync().set(false);
		Timeline.start();
		turningFrom = game.player.getYRot();
		flyStart = System.nanoTime();
		turning = true;
		seconds(FIRST_SECONDS);
		STEPS.add(() -> {
			Timeline.stop(joined);
			if (again) {
				again = false;
				joined = "again";
				opened = false;
				planned = false;
				idleFrames = 0;
				turning = false;
				game.level.disconnect();
				leaving = true;
				game.disconnect(new TitleScreen());
				leaving = false;
				return;
			}
			End.tell();
			game.stop();
		});
	}

	private static void play(Minecraft game, Spot spot, int distance) {
		var key = spot.name + "/rd" + distance;
		var at = "execute in " + Stage.world(spot.name) + " positioned " + spot.x + " 0 " + spot.z;
		STEPS.add(() -> {
			flying = null;
			if (game.options.renderDistance().get() != distance) {
				game.options.renderDistance().set(distance);
				// Otherwise the server keeps to what the file with the options says
				game.options.broadcastOptions();
			}
			command(at + " run tp @a ~ 250 ~");
			seconds(5);
			awaitChunks(spot, 60);
		});
		if (distance > 32) {
			STEPS.add(() -> awaitAllChunks(0, 0, 120));
		}
		var stage = Stage.commands(spot.name, (int) spot.x, (int) spot.z - 14);
		STEPS.add(() -> {
			stage.forEach(Duel::command);
			var y = spot.height.startsWith("=") ? spot.height.substring(1) : "~" + spot.height;
			command(at + " positioned over motion_blocking run tp @a ~ " + y + " ~ " + spot.yaw + " " + spot.pitch);
			var server = game.getSingleplayerServer();
			server.execute(() -> Loader.build(spot.name, server, (int) spot.x, (int) spot.z));
			seconds(PREPARE ? 150 : SETTLE + (distance > 16 ? 12 : 6));
		});
		STEPS.add(() -> {
			var server = game.getSingleplayerServer();
			server.execute(() -> Loader.start(spot.name, server, (int) spot.x, (int) spot.z));
			awaitWorld();
		});
		if (spot.name.startsWith("hull")) {
			STEPS.add(() -> Hull.launch(spot.x, game.player.getEyeY(), spot.z, spot.yaw, spot.pitch));
		}
		if (Reveal.WANTED != null) {
			STEPS.add(() -> {
				Reveal.start(spot.name, OUT);
				revealing = true;
			});
			return;
		}
		if (PREPARE) {
			if (spot.speed > 0) {
				STEPS.add(() -> {
					takeOff(game, new Spot(spot.name, spot.x, spot.z, spot.height, spot.yaw, spot.pitch, 12));
					seconds(spot.speed * (SECONDS + 1) / 12 + 5);
				});
				STEPS.add(() -> seconds(40));
			}
			return;
		}
		if (spot.name.equals("players")) {
			STEPS.add(() -> Guests.invite(game.level, (int) spot.x, (int) spot.z - 14));
		}
		if (spot.name.equals("farm")) {
			STEPS.add(() -> seconds(5));
			for (int round = 0; round < ROUNDS; round++) {
				sprint(key);
			}
			STEPS.add(Duel::clearStage);
			return;
		}
		for (var choice : Quality.CHOICES) {
			STEPS.add(() -> {
				choice.apply();
				cpuTimes = cpuTimes();
				startClock();
				if (choice.meshes()) {
					game.levelRenderer.allChanged();
				}
				waitForWorld = true;
				calmFrames = -20;
			});
			STEPS.add(() -> {
				System.out.printf("DUEL %-22s rebuild %s%n", key + "/" + choice.name(), rebuildCosts());
				System.out.println("DUEL " + key + "/" + choice.name() + " " + game.levelRenderer.getSectionStatistics());
				shoot(spot.name + "-rd" + distance + "-" + choice.name());
				turn(spot);
				measure(key + "/" + choice.name(), spot);
			});
			STEPS.add(() -> lookAhead(game, spot));
		}
		if (!Quality.CHOICES.isEmpty()) {
			if (!stage.isEmpty()) {
				STEPS.add(Duel::clearStage);
			}
			return;
		}
		for (int round = 0; spot.speed == 0 && round < REBUILDS; round++) {
			boolean first = round == 0;
			boolean last = round == REBUILDS - 1;
			STEPS.add(() -> {
				if (first) {
					startProfile();
				}
				cpuTimes = cpuTimes();
				startClock();
				REBUILDING.clear();
				rebuilding = true;
				if (Timeline.WANTED) {
					Timeline.start();
				}
				game.levelRenderer.allChanged();
				waitForWorld = true;
				calmFrames = -20;
			});
			STEPS.add(() -> {
				var text = rebuildCosts() + rebuildFrames("during");
				if (Boolean.getBoolean("duel.meshes")) {
					var meshes = Proof.meshes();
					if (!first) {
						var before = Set.copyOf(MESHES);
						var changed = meshes.stream().filter(mesh -> !before.contains(mesh)).toList();
						System.out.printf("DUEL %-22s %d of %d meshes came out differently than last time %s%n", key, changed.size(),
								meshes.size(), changed.stream().limit(3).toList());
					}
					MESHES.clear();
					MESHES.addAll(meshes);
					if (last) {
						write(key.replace('/', '-') + "-meshes.txt", meshes);
					}
				}
				System.out.printf("DUEL %-22s rebuild %s%n", key, text);
				waitForWorld = true;
				behindToo = true;
				calmFrames = 0;
			});
			// Nobody stands there and waits until everything is done, but whoever measures the frames after it must not start earlier than
			// others
			STEPS.add(() -> {
				rebuilding = false;
				System.out.printf("DUEL %-22s behind the player %.2f s |%s%n", key, EVERYTHING.seconds(), rebuildFrames("until then"));
				if (last) {
					stopProfile(key + "-rebuild");
				}
			});
			// Most only ever say that everything in view is built. Whoever turns around finds out about the rest
			STEPS.add(() -> {
				game.player.setYRot(spot.yaw + 180);
				game.player.yRotO = spot.yaw + 180;
				startClock();
				waitForWorld = true;
				calmFrames = 0;
			});
			STEPS.add(() -> {
				System.out.printf("DUEL %-22s turned around %.2f s%n", key, EVERYTHING.seconds());
				game.player.setYRot(spot.yaw);
				game.player.yRotO = spot.yaw;
				waitForWorld = true;
				calmFrames = 0;
			});
		}
		STEPS.add(() -> {
			Breath.start();
			waitForBreath = true;
		});
		for (int round = 0; Twin.WANTED != null && round < 2 * ROUNDS; round++) {
			boolean on = round % 2 == 0;
			STEPS.add(() -> twin(on));
			STEPS.add(() -> {
				if (Twin.TURNING && spot.speed == 0) {
					turn(spot);
				}
				measure(key + Twin.name(on), spot);
			});
			STEPS.add(() -> lookAhead(game, spot));
		}
		for (int round = 0; Twin.WANTED == null && round < ROUNDS; round++) {
			STEPS.add(() -> measure(key, spot));
			// Nobody stands still while playing
			if (spot.speed == 0 && !PROOF) {
				STEPS.add(() -> {
					turn(spot);
					measure(key + "/turn", spot);
				});
				STEPS.add(() -> lookAhead(game, spot));
			}
		}
		var changes = Stage.changes(spot.name, (int) spot.x, (int) spot.z - 14);
		if (Twin.WANTED != null && !changes.isEmpty()) {
			// What was remembered about the old things must not show up in the new picture
			STEPS.add(() -> twin(true));
			STEPS.add(() -> {
				changes.forEach(Duel::command);
				var server = game.getSingleplayerServer();
				server.execute(() -> Stage.open(server.overworld(), (int) spot.x, (int) spot.z - 14));
				seconds(2);
			});
			STEPS.add(Duel::awaitWorld);
		}
		if (spot.speed == 0) {
			STEPS.add(() -> {
				command("tick freeze");
				seconds(1);
			});
			STEPS.add(() -> {
				if (GpuCounter.WANTED) {
					shoot(spot.name + "-rd" + distance + "-clouds");
				}
				// Clouds drift with the time since the launch, so they never match
				game.options.cloudStatus().set(CloudStatus.OFF);
				seconds(0.5);
			});
			if (Twin.WANTED != null) {
				STEPS.add(() -> {
					// Enchantments shimmer with the clock
					game.options.glintSpeed().set(0.0);
					twin(false);
				});
				STEPS.add(() -> {
					Twin.shootOld();
					twin(true);
				});
				STEPS.add(() -> {
					Twin.shootNew();
					twin(false);
				});
				STEPS.add(() -> {
					Twin.compare(key, OUT);
					Twin.set(true);
				});
			}
			STEPS.add(() -> {
				shoot(spot.name + "-rd" + distance);
				if (Boolean.getBoolean("duel.panorama")) {
					// Six pictures that never see the window
					var folder = OUT.resolve(spot.name + "-panorama").toFile();
					folder.mkdirs();
					game.grabPanoramixScreenshot(folder, 1024, 1024);
				}
				game.options.cloudStatus().set(CloudStatus.FANCY);
				if (Sides.WANTED) {
					System.out.println("DUEL " + key + " sides " + Sides.compare(game, distance));
				}
				command("tick unfreeze");
				if (Boolean.getBoolean("duel.listings")) {
					Listings.save(OUT.resolve(spot.name + "-listings"));
				}
				System.out.println("DUEL " + key + " memory " + Costs.memory(OUT.resolve(key.replace('/', '-') + "-heap.txt")) + ", "
						+ Minecraft.getInstance().levelRenderer.getSectionStatistics());
				if (!stage.isEmpty()) {
					clearStage();
				}
			});
		}
	}

	private static String rebuildCosts() {
		var spent = new TreeMap<String, Double>();
		cpuTimes().forEach((thread, ns) -> spent.merge(thread.name, (ns - cpuTimes.getOrDefault(thread, 0L)) / 1e9, Double::sum));
		var text = new StringBuilder(String.format("%.2f s | cpu seconds", IN_VIEW.seconds()));
		spent.entrySet().stream().filter(entry -> entry.getValue() > 0.02)
				.forEach(entry -> text.append(String.format(" %s %.2f;", entry.getKey(), entry.getValue())));
		return text.toString();
	}

	private static String rebuildFrames(String when) {
		var sorted = REBUILDING.stream().sorted().toList();
		REBUILDING.clear();
		return String.format(" frames %s p99 %.2f ms, worst %.2f ms, %.0f fps;", when, at(sorted, .99), at(sorted, 1),
				1000 * sorted.size() / sorted.stream().mapToDouble(d -> d).sum());
	}

	private static void twin(boolean on) {
		Twin.set(on);
		seconds(0.5);
		startClock();
		waitForWorld = Twin.isPack();
		calmFrames = -20;
	}

	private static void turn(Spot spot) {
		turningFrom = spot.yaw;
		flyStart = System.nanoTime();
		turning = true;
	}

	private static void lookAhead(Minecraft game, Spot spot) {
		if (turning) {
			turning = false;
			game.player.setYRot(spot.yaw);
			game.player.yRotO = spot.yaw;
		}
	}

	private static void clearStage() {
		command("kill @e[type=!player]");
		command("forceload remove all");
		Guests.sendHome(Minecraft.getInstance().level);
	}

	/** How long the server needs for a tick when it does not have to wait for the next one. */
	private static void sprint(String key) {
		int ticks = 600;
		STEPS.add(() -> {
			startProfile();
			cpuTimes = cpuTimes();
			worldStart = System.nanoTime();
			command("tick sprint " + ticks);
			seconds(0.2);
		});
		STEPS.add(new Runnable() {
			@Override
			public void run() {
				if (Minecraft.getInstance().getSingleplayerServer().tickRateManager().isSprinting()) {
					STEPS.addFirst(this);
					return;
				}
				double ms = (System.nanoTime() - worldStart) / 1e6;
				double cpu = cpuTimes().entrySet().stream().filter(entry -> entry.getKey().name.equals("Server thread"))
						.mapToLong(entry -> entry.getValue() - cpuTimes.getOrDefault(entry.getKey(), 0L)).sum() / 1e6;
				stopProfile(key);
				System.out.printf("DUEL %-22s tick %.3f ms  cpu %.3f ms%n", key, ms / ticks, cpu / ticks);
			}
		});
	}

	private record Runner(long id, String name) {}

	/** CPU time per thread. Unlike the clock it hardly depends on what else the computer does. */
	private static Map<Runner, Long> cpuTimes() {
		var bean = ManagementFactory.getThreadMXBean();
		var times = new HashMap<Runner, Long>();
		for (var info : bean.getThreadInfo(bean.getAllThreadIds())) {
			if (info != null) {
				times.put(new Runner(info.getThreadId(), info.getThreadName().replaceAll("[0-9]+", "#")),
						Math.max(0, bean.getThreadCpuTime(info.getThreadId())));
			}
		}
		return times;
	}

	/** Commands do nothing where no chunk is, and with many mods it takes longer until one is there. */
	private static void awaitChunks(Spot spot, int tries) {
		STEPS.addFirst(() -> {
			var server = Minecraft.getInstance().getSingleplayerServer();
			boolean isThere = server.submit(() -> {
				var level = server.getLevel(ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(Stage.world(spot.name))));
				var middle = new ChunkPos(BlockPos.containing(spot.x, 0, spot.z));
				return ChunkPos.rangeClosed(middle, 4).allMatch(chunk -> level.isPositionEntityTicking(chunk.getWorldPosition()));
			}).join();
			if (isThere) {
				return;
			} else if (tries == 0) {
				throw new IllegalStateException("No chunks at " + spot);
			}
			seconds(1);
			awaitChunks(spot, tries - 1);
		});
	}

	/** Far away the server needs minutes for new land, and what has not come yet makes everything look faster than it is. */
	private static void awaitAllChunks(int before, int calm, int tries) {
		int now = Minecraft.getInstance().level.getChunkSource().getLoadedChunksCount();
		System.out.printf("DUEL chunks %,d%n", now);
		if (now == before && calm == 3 || tries == 0) {
			return;
		}
		seconds(10);
		STEPS.addFirst(() -> awaitAllChunks(now, now == before ? calm + 1 : 0, tries - 1));
	}

	private static void startClock() {
		worldStart = System.nanoTime();
		IN_VIEW.start(worldStart);
		EVERYTHING.start(worldStart);
	}

	/** Takes the time from now until this is true and nothing in view is missing. */
	private static void rehearse() {
		for (int time = 0; time < 6; time++) {
			int pack = 1 - time % 2;
			STEPS.add(() -> await(Rehearsal.select(pack)));
			STEPS.add(() -> System.out.printf("DUEL swap to %d %s%n", pack + 1, awaited()));
			STEPS.add(() -> seconds(2));
		}
		for (var dimension : List.of("the_nether", "overworld", "the_end", "overworld")) {
			STEPS.add(() -> {
				command("execute in minecraft:" + dimension + " run tp @a 20 100 20 45 20");
				await(() -> Minecraft.getInstance().level.dimension().location().getPath().equals(dimension) && Shading.isOn()
						&& !Shading.isLoading());
			});
			STEPS.add(() -> System.out.printf("DUEL travel to %s %s%n", dimension, awaited()));
			STEPS.add(() -> seconds(2));
		}
	}

	static void await(BooleanSupplier other) {
		awaited = other;
		REBUILDING.clear();
		rebuilding = true;
		awaitWorld();
	}

	static String awaited() {
		awaited = () -> true;
		rebuilding = false;
		return String.format("%.2f s |%s", IN_VIEW.seconds(), rebuildFrames("during"));
	}

	static void awaitWorld() {
		waitForWorld = true;
		calmFrames = 0;
		startClock();
	}

	private static void takeOff(Minecraft game, Spot spot) {
		flyY = game.player.getY();
		flyStart = System.nanoTime();
		flying = spot;
	}

	private static void measure(String key, Spot spot) {
		if (GpuGuard.busy()) {
			STEPS.addFirst(() -> measure(key, spot));
			return;
		}
		var game = Minecraft.getInstance();
		if (spot.speed > 0) {
			takeOff(game, spot);
		} else if (turning) {
			// After waiting for the card it would measure another part of the circle
			turn(spot);
		}
		seconds(0.5);
		STEPS.addFirst(() -> {
			GpuTimer.reset();
			FRAMES.clear();
			WHY.clear();
			PARTS.clear();
			CPU.clear();
			TICKS.clear();
			TICK_FRAMES.clear();
			animating = 0;
			threads = Costs.threads();
			measureStart = System.nanoTime();
			measuring = true;
			if (PROOF) {
				Proof.result();
			}
			startProfile();
			seconds(SECONDS);
			STEPS.addFirst(() -> finish(key, spot));
		});
	}

	private static void finish(String key, Spot spot) {
		measuring = false;
		long start = measureStart, end = System.nanoTime();
		stopProfile(key);
		Timeline.stop(key);
		if (Stock.WANTED) {
			Stock.print();
		}
		if (spot.speed > 0) {
			// Back to the start, so the next round flies over the same chunks
			flying = null;
			Minecraft.getInstance().player.setPos(spot.x, flyY, spot.z);
		}
		var gpu = GpuTimer.frames().stream().map(n -> n / 1e6).sorted().toList();
		var frames = FRAMES.stream().sorted().toList();
		var cpu = CPU.stream().sorted().toList();
		double mean = FRAMES.stream().mapToDouble(d -> d).average().orElse(0);
		var text = new StringBuilder(String.format("DUEL %-22s frame %.3f ms  fps %.0f  p99 %.2f ms  cpu %.3f ms  gpu %.3f ms  %s |", key,
				mean, 1000 / mean, at(frames, .99), at(cpu, .5), at(gpu, .5), GpuGuard.state()));
		text.append(String.format(" input delay %.3f ms;", at(GpuTimer.delays().stream().map(n -> n / 1e6).sorted().toList(), .5)));
		text.append(" ").append(Causes.of(FRAMES, WHY));
		if (Parts.WANTED) {
			text.append(Parts.of(FRAMES, PARTS));
		}
		text.append(String.format(" with a tick %.2f; tick %.2f; its textures %.2f;", at(TICK_FRAMES.stream().sorted().toList(), .5),
				at(TICKS.stream().sorted().toList(), .5), animating / 1e6 / Math.max(1, TICKS.size())));
		GpuTimer.perFrame().forEach((label, ms) -> text.append(String.format(" %s %.3f;", label, ms)));
		text.append(" ").append(GpuTimer.between()).append(";");
		// Whatever else ran at the same time took power and memory from the frames
		Costs.threads().forEach((name, seconds) -> {
			double more = seconds - threads.getOrDefault(name, 0D);
			if (more > 0.05 * (end - start) / 1e9) {
				text.append(String.format(" thread:%s %.2f s;", name, more));
			}
		});
		GpuTimer.cpuTotals().forEach((label, ns) -> text.append(String.format(" cpu:%s %.3f;", label, ns / 1e6 / FRAMES.size())));
		if (PROOF) {
			text.append("\nDUEL ").append(key).append(' ').append(Proof.result());
		}
		seconds(Math.max(spot.speed > 0 ? 8 : 0, GpuGuard.delay()));
		STEPS.addFirst(() -> {
			if (GpuGuard.disturbed(start, end)) {
				measure(key, spot);
				return;
			}
			System.out.println(text);
			if (GpuCounter.WANTED) {
				GpuCounter.report(key);
			}
		});
	}

	static double at(List<Double> sorted, double quantile) {
		return sorted.isEmpty() ? 0 : sorted.get(Math.min(sorted.size() - 1, (int) (sorted.size() * quantile)));
	}

	private static void startProfile() {
		profile = Profile.start();
		PROFILED.clear();
	}

	private static void stopProfile(String key) {
		if (profile == null) {
			return;
		}
		Profile.stop(profile, OUT, key);
		write(key.replace('/', '-') + "-frames.txt", PROFILED);
		profile = null;
	}

	private static void write(String name, List<String> lines) {
		try {
			Files.createDirectories(OUT);
			Files.write(OUT.resolve(name), lines);
		} catch (IOException failure) {
			throw new IllegalStateException(failure);
		}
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
