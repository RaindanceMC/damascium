package de.raindancer118.damascium.duel;

import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.InactivityFpsLimit;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.AccessibilityOnboardingScreen;
import net.minecraft.client.gui.screens.BackupConfirmScreen;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.ErrorScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.multiplayer.WarningScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

/**
 * The duel for 26.4.1: the same places, switches and lines as the one for 1.21.1, without its stages. One launch measures one renderer.
 * Knows nothing about Sodium or Damascium, except for -Dduel.proof=true: then every place is looked at in many directions, each once with
 * and once without leaving out what is hidden. -Dduel.switches=true tries out {@link Switches} instead, and -Dduel.still=true holds on to
 * what moves by itself.
 */
public final class Duel {
	private static final String WORLD = "duel";
	private static final long SEED = Long.getLong("duel.seed", 942714703183566767L);
	private static final Path OUT = Path.of(System.getProperty("duel.out", "duel-out"));
	private static final double SECONDS = Double.parseDouble(System.getProperty("duel.seconds", "3"));
	private static final int ROUNDS = Integer.getInteger("duel.rounds", 2);
	private static final int REBUILDS = Integer.getInteger("duel.rebuilds", 1);
	private static final String[] DISTANCES = System.getProperty("duel.rd", "8,16,32").split(",");
	private static final boolean PROOF = Boolean.getBoolean("duel.proof");
	/** Saves the pictures that are the same as well. */
	private static final boolean KEEP = Boolean.getBoolean("duel.keep");
	/** Nothing moves by itself, so the pictures of two games can be compared. */
	public static final boolean STILL = Boolean.getBoolean("duel.still");
	private static final boolean PREPARE = Boolean.getBoolean("duel.prepare");
	private static final boolean SWITCHES = Boolean.getBoolean("duel.switches");
	private static final int DIRECTIONS = 24;
	/** From this share on the server does not wait for the next tick, it goes round in circles. */
	private static final double NEVER_ASLEEP = 0.95;
	/** So often a measurement is repeated while the graphics card runs slowly, and so long it may rest before that, in seconds. */
	private static final int MOST_REPEATS = Integer.getInteger("duel.repeats", 4);
	private static final double REST = 6;

	/** name x z heightAboveGround|=height yaw pitch [flight speed in blocks/s]. */
	private record Spot(String name, double x, double z, String height, float yaw, float pitch, double speed) {}

	/** Whether to draw what is hidden as well, null to let {@code Trial} decide. */
	public static Boolean everything;

	private static final Deque<Runnable> STEPS = new ArrayDeque<>();
	private static final List<Double> FRAMES = new ArrayList<>();
	private static final List<Double> CPU = new ArrayList<>();
	private static final List<Double> TICKS = new ArrayList<>();
	private static boolean opened;
	private static boolean planned;
	private static long openedAt;
	private static int idleFrames;
	private static long waitUntil;
	private static boolean waitForWorld;
	private static int calmFrames;
	/** The last frame before them. They are only there to be sure, so a rebuild ended here. */
	private static long lastBusy;
	private static long worldStart;
	private static int complaints;
	private static long lastFrame;
	private static boolean measuring;
	private static long measuringSince;
	private static long serverBefore;
	private static int repeats;
	private static Spot flying;
	private static boolean turning;
	private static float turningFrom;
	/** Turns back a little in each frame. After one jump Sodium goes on without the terrain at the edge, and looks faster than it is. */
	private static boolean turningBack;
	private static final float DEGREES_BACK = 0.1F;
	private static double flyY;
	private static long flyStart;
	/** Pictures the graphics card has not handed back yet. */
	private static int awaited;
	private static int compared;
	private static long different;
	private static int worst;
	/** Pixels that differ next to another one. */
	private static int sideBySide;

	private Duel() {}

	public static void clientTick(long nanos) {
		if (measuring) {
			TICKS.add(nanos / 1e6);
		}
	}

	public static void cpuFrame(long nanos) {
		if (measuring) {
			CPU.add(nanos / 1e6);
		}
	}

	public static void afterFrame() {
		var game = Minecraft.getInstance();
		if (Studio.FOLDER != null) {
			Studio.afterFrame(game);
			return;
		}
		if (Here.isLoading(game)) {
			return;
		}
		if (!opened) {
			if (Here.screen(game) != null && ++idleFrames > 60) {
				opened = true;
				System.out.println("DUEL start " + Costs.sinceLaunch());
				openedAt = System.nanoTime();
				open(game);
			}
			return;
		}
		if (game.level == null || game.player == null || game.getSingleplayerServer() == null) {
			if (Here.screen(game) != null) {
				clickThrough(Here.screen(game));
			}
			return;
		}
		if (!planned) {
			planned = true;
			System.out.println("DUEL join %.2f s, since launch %s".formatted((System.nanoTime() - openedAt) / 1e9, Costs.sinceLaunch()));
			plan(game);
		}
		if (Here.screen(game) != null && !SWITCHES) {
			Here.show(game, null);
		}
		if (Split.IS_ON) {
			Split.nextFrame(measuring);
		}
		long now = System.nanoTime();
		if (measuring) {
			FRAMES.add((now - lastFrame) / 1e6);
		}
		lastFrame = now;
		if (flying != null) {
			fly(game, (now - flyStart) / 1e9);
		} else if (turning) {
			look(game, (float) (turningFrom + 45 * Math.sin((now - flyStart) / 1e9 * 1.3)));
		} else if (turningBack) {
			float left = turningFrom - game.player.getYRot();
			turningBack = Math.abs(left) > DEGREES_BACK;
			look(game, turningBack ? game.player.getYRot() + Math.copySign(DEGREES_BACK, left) : turningFrom);
			return;
		}
		if (now < waitUntil || awaited > 0) {
			return;
		}
		if (waitForWorld) {
			boolean built = game.levelRenderer.hasRenderedAllSections();
			if (!built) {
				lastBusy = now;
			}
			calmFrames = built ? calmFrames + 1 : 0;
			if (!isCalm(now) && now - worldStart < 120e9) {
				if (now - worldStart > 20e9 * (complaints + 1)) {
					complaints++;
					System.out.println("DUEL still waits for the world, " + calmFrames + " calm frames"
							+ (Loader.isLoaded("damascium") ? ", " + Switches.sections() : ""));
				}
				return;
			}
			waitForWorld = false;
		}
		if (!STEPS.isEmpty()) {
			STEPS.poll().run();
		}
	}

	private static void look(Minecraft game, float yaw) {
		game.player.setYRot(yaw);
		game.player.yRotO = yaw;
	}

	private static void fly(Minecraft game, double t) {
		double angle = Math.toRadians(flying.yaw);
		var player = game.player;
		player.setPos(flying.x - Math.sin(angle) * flying.speed * t, flyY, flying.z + Math.cos(angle) * flying.speed * t);
		player.setOldPosAndRot();
		// Looks around while flying, like a player does
		player.setXRot(flying.pitch);
		look(game, flying.yaw + (float) (50 * Math.sin(t * 1.3)));
	}

	static void clickThrough(Screen screen) {
		if (screen instanceof BackupConfirmScreen || screen instanceof ConfirmScreen || screen instanceof AccessibilityOnboardingScreen
				|| screen instanceof WarningScreen || screen instanceof ErrorScreen) {
			var buttons = screen.children().stream().filter(Button.class::isInstance).map(Button.class::cast).toList();
			int pick = screen instanceof BackupConfirmScreen ? Math.min(1, buttons.size() - 1) : 0;
			if (!buttons.isEmpty()) {
				buttons.get(pick).onPress(null);
			}
		}
	}

	static void open(Minecraft game) {
		if (game.getLevelSource().levelExists(WORLD)) {
			game.createWorldOpenFlows().openWorld(WORLD, () -> System.out.println("DUEL open cancelled"));
			return;
		}
		game.createWorldOpenFlows().createFreshLevel(WORLD, Fresh.settings(WORLD), new WorldOptions(SEED, true, false),
				WorldPresets::createNormalWorldDimensions, Here.screen(game));
	}

	static void command(String command) {
		var server = Minecraft.getInstance().getSingleplayerServer();
		if (server == null) {
			// On a server of somebody else the player has to be allowed to
			Minecraft.getInstance().getConnection().sendCommand(command);
			return;
		}
		server.execute(() -> server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command));
	}

	static void step(double seconds, Runnable action) {
		STEPS.add(() -> {
			action.run();
			seconds(seconds);
		});
	}

	private static void seconds(double seconds) {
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
		var expected = Map.of("damascium", List.of("damascium"), "vanilla", List.<String>of(), "sodium", List.of("sodium"), "sodiumextra",
				List.of("sodium", "sodium-extra"),
				"stack", List.of("sodium", "lithium"), "nvidium", List.of("sodium", "nvidium"), "honeydusk", List.of("honeydusk"),
				"honeyduskplain",
				List.of("honeydusk")).get(fighter);
		for (var mod : List.of("damascium", "sodium", "sodium-extra", "lithium", "nvidium", "honeydusk")) {
			if (Loader.isLoaded(mod) != expected.contains(mod)) {
				throw new IllegalStateException("This is supposed to be the " + fighter + " launch, but " + mod + " says otherwise");
			}
		}
	}

	private static void plan(Minecraft game) {
		checkFighter();
		GpuClock.start();
		STEPS.add(() -> {
			Here.showHud(game, false);
			game.options.pauseOnLostFocus = false;
			game.options.framerateLimit().set(260);
			game.options.enableVsync().set(false);
			// After a minute without a key or the mouse Minecraft draws 30 frames per second otherwise
			game.options.inactivityFpsLimit().set(InactivityFpsLimit.MINIMIZED);
			for (var line : List.of("gamemode spectator @a", "gamerule advance_time false", "gamerule advance_weather false",
					"gamerule spawn_mobs false", "gamerule random_tick_speed 0",
					"gamerule send_command_feedback false", "gamerule fire_spread_radius_around_player 0", "weather clear", "time set 6000",
					"kill @e[type=!player]")) {
				command(line);
			}
			seconds(2);
		});
		if (SWITCHES) {
			Switches.plan(game);
		}
		for (var distance : SWITCHES ? new String[0] : PREPARE ? new String[] {"32"} : DISTANCES) {
			for (var spot : spots()) {
				play(game, spot, Integer.parseInt(distance));
			}
		}
		STEPS.add(() -> {
			System.out.println("DUEL done");
			game.stop();
		});
	}

	private static void play(Minecraft game, Spot spot, int distance) {
		var key = spot.name + "/rd" + distance;
		STEPS.add(() -> {
			flying = null;
			if (game.options.renderDistance().get() != distance) {
				game.options.renderDistance().set(distance);
			}
			command("execute positioned " + spot.x + " 0 " + spot.z + " run tp @a ~ 250 ~");
			seconds(5);
			awaitChunks(spot, 60);
		});
		var stage = Stage.commands(spot.name, (int) spot.x, (int) spot.z - 14);
		STEPS.add(() -> {
			stage.forEach(Duel::command);
			var y = spot.height.startsWith("=") ? spot.height.substring(1) : "~" + spot.height;
			command("execute positioned " + spot.x + " 0 " + spot.z + " positioned over motion_blocking run tp @a ~ " + y + " ~ " + spot.yaw
					+ " " + spot.pitch);
			seconds(PREPARE ? 150 : distance > 16 ? 12 : 6);
		});
		STEPS.add(Duel::awaitWorld);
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
		if (PROOF) {
			prove(game, spot, key);
			return;
		}
		if (spot.name.equals("farm")) {
			STEPS.add(() -> seconds(5));
			for (int round = 0; round < ROUNDS; round++) {
				sprint(key);
			}
			STEPS.add(Duel::clearStage);
			return;
		}
		for (int round = 0; spot.speed == 0 && round < REBUILDS; round++) {
			STEPS.add(() -> {
				Here.rebuild(game);
				awaitWorld();
				calmFrames = -20;
			});
			STEPS.add(() -> System.out
					.println("DUEL %-22s rebuild %.2f s".formatted(key, (Math.max(lastBusy, worldStart) - worldStart) / 1e9)));
		}
		for (int round = 0; round < ROUNDS; round++) {
			STEPS.add(() -> measure(game, key, spot));
			// Nobody stands still while playing
			if (spot.speed == 0) {
				STEPS.add(() -> {
					turningFrom = spot.yaw;
					flyStart = System.nanoTime();
					turning = true;
					measure(game, key + "/turn", spot);
				});
				STEPS.add(() -> {
					turning = false;
					turningBack = true;
				});
			}
		}
		if (spot.speed == 0) {
			STEPS.add(() -> freeze(game));
			STEPS.add(() -> shoot(image -> save(image, spot.name + "-rd" + distance)));
			STEPS.add(() -> {
				unfreeze(game);
				System.out.println("DUEL " + key + " memory " + Costs.memory(OUT.resolve(key.replace('/', '-') + "-heap.txt")));
				CardMemory.print(key);
			});
			if (!stage.isEmpty()) {
				STEPS.add(Duel::clearStage);
			}
		}
	}

	private static void clearStage() {
		command("kill @e[type=!player]");
		command("forceload remove all");
	}

	/** How long the server needs for a tick when it does not have to wait for the next one. */
	private static void sprint(String key) {
		int ticks = 600;
		long[] before = new long[1];
		STEPS.add(() -> {
			before[0] = serverNanos();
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
				System.out.println("DUEL %-22s tick %.3f ms  cpu %.3f ms".formatted(key, (System.nanoTime() - worldStart) / 1e6 / ticks,
						(serverNanos() - before[0]) / 1e6 / ticks));
			}
		});
	}

	/** What the server's thread has worked so far. */
	private static long serverNanos() {
		return ManagementFactory.getThreadMXBean()
				.getThreadCpuTime(Minecraft.getInstance().getSingleplayerServer().getRunningThread().threadId());
	}

	private static void freeze(Minecraft game) {
		command("tick freeze");
		// Clouds drift with the time since the launch, so they never match
		game.options.cloudStatus().set(CloudStatus.OFF);
		// How far a new section has faded in depends on the time as well
		game.options.chunkSectionFadeInTime().set(0.0);
		seconds(1);
	}

	private static void unfreeze(Minecraft game) {
		command("tick unfreeze");
		game.options.cloudStatus().set(CloudStatus.FANCY);
		game.options.chunkSectionFadeInTime().set(0.75);
	}

	/** Every direction is new for the first of its two frames, and that has to be complete as well. */
	private static void prove(Minecraft game, Spot spot, String key) {
		STEPS.add(() -> {
			freeze(game);
			compared = 0;
			different = 0;
			worst = 0;
			sideBySide = 0;
		});
		for (int i = 0; i < DIRECTIONS; i++) {
			float yaw = spot.yaw + 137 * i;
			var name = key.replace('/', '-') + "-" + i;
			STEPS.add(() -> {
				everything = false;
				look(game, yaw);
				game.player.setXRot(spot.pitch);
			});
			// What was hidden before gets drawn the moment it is not any more
			var pictures = new NativeImage[2];
			STEPS.add(() -> {
				shoot(image -> pictures[0] = image);
				everything = true;
			});
			STEPS.add(() -> shoot(image -> pictures[1] = image));
			STEPS.add(() -> compare(name, pictures));
		}
		STEPS.add(() -> {
			everything = null;
			unfreeze(game);
			System.out.println(
					"DUEL %-22s %d views, %d pixels differ, at most %d in one, %d side by side%s".formatted(key, compared, different,
							worst,
							sideBySide,
							Loader.isLoaded("damascium") ? ", " + Switches.sections() : ""));
		});
	}

	private static void compare(String name, NativeImage[] pictures) {
		int[] without = pictures[0].getPixels();
		int[] with = pictures[1].getPixels();
		var differing = new BitSet();
		for (int i = 0; i < with.length; i++) {
			differing.set(i, without[i] != with[i]);
		}
		int count = differing.cardinality();
		int width = pictures[1].getWidth();
		for (int neighbour : new int[] {1, width - 1, width, width + 1}) {
			sideBySide += differing.stream().filter(i -> differing.get(i + neighbour)).count();
		}
		// A picture of nothing would always be right
		if (Arrays.stream(with).distinct().limit(100).count() < 100) {
			System.out.println("DUEL " + name + " FAILED, there is nothing in the picture");
		}
		compared++;
		different += count;
		worst = Math.max(worst, count);
		if (count > 0 || KEEP) {
			save(pictures[0], name + "-without");
			save(pictures[1], name + "-with");
		} else {
			pictures[0].close();
			pictures[1].close();
		}
	}

	/** Commands do nothing where no chunk is. */
	private static void awaitChunks(Spot spot, int tries) {
		STEPS.addFirst(() -> {
			var server = Minecraft.getInstance().getSingleplayerServer();
			boolean isThere = server.submit(() -> {
				for (int i = 0; i < 81; i++) {
					if (!server.overworld()
							.isPositionEntityTicking(BlockPos.containing(spot.x + 16 * (i % 9 - 4), 0, spot.z + 16 * (i / 9 - 4)))) {
						return false;
					}
				}
				return true;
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

	/** Without a graphics card 60 frames take seconds, and in some cave below water or grass always changes a block meanwhile. */
	private static boolean isCalm(long now) {
		return calmFrames >= 60 || calmFrames >= 3 && now - worldStart > 20e9;
	}

	private static void awaitWorld() {
		waitForWorld = true;
		calmFrames = 0;
		complaints = 0;
		worldStart = System.nanoTime();
	}

	private static void takeOff(Minecraft game, Spot spot) {
		flyY = game.player.getY();
		flyStart = System.nanoTime();
		flying = spot;
	}

	private static void measure(Minecraft game, String key, Spot spot) {
		if (spot.speed > 0) {
			takeOff(game, spot);
		}
		seconds(0.5);
		STEPS.addFirst(() -> {
			FRAMES.clear();
			CPU.clear();
			TICKS.clear();
			measuringSince = System.nanoTime();
			serverBefore = serverNanos();
			measuring = true;
			seconds(SECONDS);
			STEPS.addFirst(() -> finish(game, key, spot));
		});
	}

	private static void finish(Minecraft game, String key, Spot spot) {
		measuring = false;
		int megahertz = GpuClock.mean(measuringSince, System.nanoTime());
		double awake = (double) (serverNanos() - serverBefore) / (System.nanoTime() - measuringSince);
		if (spot.speed > 0) {
			// Back to the start, so the next round flies over the same chunks
			flying = null;
			game.player.setPos(spot.x, flyY, spot.z);
			seconds(8);
		}
		if (GpuClock.isSlow(megahertz) && repeats++ < MOST_REPEATS) {
			System.out.println("DUEL %-22s again, the graphics card only had %d MHz".formatted(key, megahertz));
			seconds(spot.speed > 0 ? 8 : REST);
			STEPS.addFirst(() -> measure(game, key, spot));
			return;
		}
		repeats = 0;
		double mean = FRAMES.stream().mapToDouble(d -> d).average().orElse(0);
		System.out.println(
				"DUEL %-22s frame %.3f ms  fps %.0f  p99 %.2f ms  cpu %.3f ms | tick %.2f; server awake %.0f %%%s; %d MHz".formatted(key,
						mean,
						1000 / mean,
						at(FRAMES, .99), at(CPU, .5), at(TICKS, .5), 100 * awake, awake > NEVER_ASLEEP ? ", it never sleeps" : "",
						megahertz));
		if (Split.IS_ON) {
			Split.print(key);
		}
	}

	private static double at(List<Double> values, double quantile) {
		var sorted = values.stream().sorted().toList();
		return sorted.isEmpty() ? 0 : sorted.get(Math.min(sorted.size() - 1, (int) (sorted.size() * quantile)));
	}

	/** Of the last frame, some frames later. */
	static void shoot(Consumer<NativeImage> then) {
		awaited++;
		Screenshot.takeScreenshot(Here.picture(Minecraft.getInstance()), image -> {
			awaited--;
			then.accept(image);
		});
	}

	static void save(NativeImage image, String name) {
		try (image) {
			Files.createDirectories(OUT);
			image.writeToFile(OUT.resolve(name + ".png"));
		} catch (IOException failure) {
			throw new IllegalStateException(failure);
		}
	}
}
