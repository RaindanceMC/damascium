package de.raindancer118.damascium.duel;

import com.mojang.blaze3d.platform.GlUtil;
import de.raindancer118.damascium.duel.check.Checks;
import de.raindancer118.damascium.engine.LatePrograms;
import de.raindancer118.damascium.engine.Proof;
import de.raindancer118.damascium.horizon.ShapesCheck;
import de.raindancer118.damascium.shading.Rehearsal;
import de.raindancer118.damascium.shading.Shading;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.AccessibilityOnboardingScreen;
import net.minecraft.client.gui.screens.BackupConfirmScreen;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.ErrorScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.WarningScreen;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

/**
 * Plays the same scenes in the same world, whoever renders them. One launch measures one renderer, tools/duel.sh alternates the launches.
 * Knows nothing about Sodium or Damascium, so neither gets special treatment.
 *
 * <p>The mixins tell this class about every frame. It opens the world and plans what happens there: a {@link Scene} for each {@link Spot}
 * and render distance. {@link Steps} runs through the plan, {@link Measurement} takes the times and {@link WorldClock} waits for the world.
 */
public final class Duel {
	/** Damascium only: spins the camera and lets {@link Proof} check every frame. */
	static final boolean PROOF = System.getProperty("duel.proof") != null;
	/** Only makes the land that the others will be measured in. */
	static final boolean PREPARE = Boolean.getBoolean("duel.prepare");

	private static final String WORLD = "duel";
	private static final long SEED = Long.getLong("duel.seed", 942714703183566767L);
	private static final String[] DISTANCES = System.getProperty("duel.rd", "8,16,32").split(",");
	/** Not asked in {@link Show}, which only loads next to Damascium. */
	private static final boolean SHOW = Boolean.getBoolean("duel.show");
	/** The title screen needs a moment before it is as fast as it gets. */
	private static final int IDLE_FRAMES = 60;

	private static final boolean MEASURES_JOINING = Boolean.getBoolean("duel.first");
	private static final double JOINING_SECONDS = 15;
	/** Whether to leave after that and join once more, now that Java has compiled everything. */
	private static boolean joinsAgain = Boolean.getBoolean("duel.again");
	private static String joinName = "first";

	/** What each fighter consists of, of the mods in {@link #RIVALS}. */
	private static final Map<String, List<String>> FIGHTERS = Map.of("damascium", List.of("damascium"), "vanilla", List.of(), "lean",
			List.of("ferritecore"), "sodium", List.of("sodium"), "sodiumextra", List.of("sodium", "sodium-extra"), "iris",
			List.of("sodium", "iris"), "stack", List.of("sodium", "lithium", "ferritecore"), "stackiris",
			List.of("sodium", "lithium", "ferritecore", "iris"), "nvidium", List.of("sodium", "nvidium"), "vulkanmod",
			List.of("vulkanmod"));
	private static final List<String> RIVALS = List.of("damascium", "sodium", "sodium-extra", "iris", "lithium", "ferritecore", "nvidium",
			"vulkanmod");

	/** The game opens the world by itself at the end of its start, as launchers can ask for. */
	private static final boolean IS_QUICK = Boolean.getBoolean("duel.quick");

	private static boolean isOpened;
	private static boolean isPlanned;
	private static int idleFrames;
	private static long openedAt;
	/** The server takes a few frames to stop. */
	private static boolean isLeaving;
	private static long lastFrame;

	private Duel() {}

	public static void clientTick(long nanos) {
		Causes.TICK.happened();
		Measurement.tick(nanos);
	}

	/** Animated textures belong to the tick, too. */
	public static void animated(long nanos) {
		Measurement.animation(nanos);
	}

	public static void cpuFrame(long nanos) {
		Measurement.cpuFrame(nanos);
	}

	public static void afterFrame() {
		Loud.listen();
		if (Minecraft.getInstance().screen instanceof DisconnectedScreen screen) {
			throw new IllegalStateException("Thrown out of the world: " + screen.getTitle().getString());
		}
		if (SHOW) {
			if (Minecraft.getInstance().screen instanceof BackupConfirmScreen screen) {
				clickThrough(screen);
			}
			Show.afterFrame();
			return;
		}
		var game = Minecraft.getInstance();
		if (IS_QUICK && isOurs() && game.level == null) {
			// Nobody sees a menu then, so what is made while the world loads comes early enough
			LatePrograms.opensWorld();
		}
		if (game.getOverlay() != null) {
			long now = System.nanoTime();
			WorldClock.loadingFrame(now, (now - lastFrame) / 1e6);
			lastFrame = now;
		} else if (!isOpened && IS_QUICK) {
			startIsOver();
		} else if (!isOpened) {
			openOnceIdle(game);
		} else if (game.level == null || game.player == null || game.getSingleplayerServer() == null && !Joined.IS_WANTED) {
			if (game.screen != null) {
				clickThrough(game.screen);
			}
		} else {
			afterFrameInWorld(game);
		}
	}

	private static void afterFrameInWorld(Minecraft game) {
		if (!isPlanned) {
			isPlanned = true;
			System.out.println("DUEL join %.2f s, since launch %s".formatted((System.nanoTime() - openedAt) / 1e9, Costs.sinceLaunch()));
			checkFighter();
			if (MEASURES_JOINING) {
				measureJoining(game);
			} else if (Joined.IS_WANTED) {
				Joined.plan();
				planEnd(game);
			} else {
				plan(game);
			}
		}
		if (game.screen != null && !FirstTimes.IS_WANTED) {
			game.setScreen(null);
		}
		long now = System.nanoTime();
		double ms = (now - lastFrame) / 1e6;
		int causes = Causes.take();
		long[] parts = Parts.take();
		WorldClock.frame(ms);
		Timeline.frame(now, lastFrame);
		Measurement.frame(ms, causes, parts);
		FirstTimes.frame(ms);
		lastFrame = now;
		Motion.afterFrame(now);
		Steps.afterFrame(now);
	}

	// Into the world

	private static void openOnceIdle(Minecraft game) {
		if (isLeaving || game.screen == null || ++idleFrames <= IDLE_FRAMES || Rehearsal.IS_WANTED && !Rehearsal.isDone()) {
			return;
		}
		startIsOver();
		if (Joined.IS_WANTED) {
			Joined.open(game);
			return;
		}
		open(game, WORLD, SEED);
	}

	/** @param seed for a world that is not there yet */
	static void open(Minecraft game, String world, long seed) {
		if (game.getLevelSource().levelExists(world)) {
			game.createWorldOpenFlows().openWorld(world, () -> System.out.println("DUEL open cancelled"));
			return;
		}
		var settings = new LevelSettings(world, GameType.SPECTATOR, false, Difficulty.PEACEFUL, true, new GameRules(),
				WorldDataConfiguration.DEFAULT);
		game.createWorldOpenFlows().createFreshLevel(world, settings, new WorldOptions(seed, true, false),
				WorldPresets::createNormalWorldDimensions, game.screen);
	}

	private static void startIsOver() {
		isOpened = true;
		System.out.println("DUEL start " + Costs.sinceLaunch());
		System.out.println("DUEL drawn by " + GlUtil.getRenderer() + ", " + GlUtil.getOpenGLVersion());
		if (isOurs() && !IS_QUICK) {
			LatePrograms.opensWorld();
		}
		openedAt = System.nanoTime();
	}

	/** Says yes to whatever Minecraft asks on the way, but wants no backup. */
	private static void clickThrough(Screen screen) {
		if (screen instanceof AccessibilityOnboardingScreen) {
			// Its first button only turns the narrator on and off
			screen.onClose();
			return;
		}
		boolean isBackup = screen instanceof BackupConfirmScreen;
		if (isBackup || screen instanceof ConfirmScreen || screen instanceof WarningScreen || screen instanceof ErrorScreen) {
			var buttons = screen.children().stream().filter(Button.class::isInstance).map(Button.class::cast).toList();
			if (!buttons.isEmpty()) {
				buttons.get(isBackup ? Math.min(1, buttons.size() - 1) : 0).onPress();
			}
		}
	}

	private static boolean isOurs() {
		return Loader.isLoaded("damascium");
	}

	private static void end() {
		if (isOurs()) {
			LatePrograms.tell();
		}
		End.tell();
	}

	/** A duel against the wrong opponent would go unnoticed otherwise. */
	private static void checkFighter() {
		var fighter = System.getProperty("duel.mod", "damascium");
		var expected = FIGHTERS.get(fighter);
		// Whoever plays with -Dduel.with wants others beside the fighter
		boolean isOpen = System.getProperty("duel.with") != null;
		for (var mod : RIVALS) {
			boolean isThere = Loader.isLoaded(mod);
			if (isThere != expected.contains(mod) && !(isThere && isOpen)) {
				throw new IllegalStateException("This is supposed to be the " + fighter + " launch, but " + mod + " says otherwise");
			}
		}
	}

	// What happens there

	private static void plan(Minecraft game) {
		Steps.add(() -> quieten(game));
		if (Script.FILE != null) {
			Script.plan(game);
			planEnd(game);
			return;
		}
		if (FirstTimes.IS_WANTED) {
			FirstTimes.plan(game, (seconds, action) -> Steps.add(() -> {
				action.run();
				Steps.pause(seconds);
			}), Duel::command, game::setScreen);
			planEnd(game);
			return;
		}
		for (var distance : PREPARE ? new String[] {"32"} : DISTANCES) {
			for (var spot : Spot.all()) {
				new Scene(spot, Integer.parseInt(distance)).plan();
			}
		}
		if (Swap.TIMES > 0) {
			Swap.plan();
		}
		if (ShapesCheck.IS_WANTED) {
			Steps.add(ShapesCheck::print);
		}
		if (Rehearsal.IS_WANTED) {
			planRehearsal();
		}
		if (Reload.TIMES > 0) {
			Reload.plan();
		}
		planEnd(game);
	}

	private static void planEnd(Minecraft game) {
		Steps.add(() -> {
			Checks.print();
			end();
			game.stop();
		});
	}

	/** Turns off everything that would be different in the next launch. */
	private static void quieten(Minecraft game) {
		game.options.hideGui = !Boolean.getBoolean("duel.hand");
		unlockFrames(game);
		List.of("gamemode spectator @a", "gamerule doDaylightCycle false", "gamerule doWeatherCycle false", "gamerule doMobSpawning false",
				"gamerule randomTickSpeed 0", "gamerule sendCommandFeedback false", "gamerule doFireTick false", "weather clear",
				"time set " + Integer.getInteger("duel.time", 6000), "kill @e[type=!player]").forEach(Duel::command);
		if (Boolean.getBoolean("duel.meshes")) {
			command("tick freeze");
		}
		Steps.pause(2);
	}

	private static void unlockFrames(Minecraft game) {
		game.options.pauseOnLostFocus = false;
		game.options.framerateLimit().set(260);
		game.options.enableVsync().set(false);
	}

	/** What everybody sees right after joining, when nothing has run before. */
	private static void measureJoining(Minecraft game) {
		unlockFrames(game);
		Timeline.start();
		Motion.turn(game.player.getYRot());
		Steps.pause(JOINING_SECONDS);
		Steps.add(() -> {
			Timeline.stop(joinName);
			if (joinsAgain) {
				joinsAgain = false;
				joinName = "again";
				leave(game);
			} else {
				end();
				game.stop();
			}
		});
	}

	private static void leave(Minecraft game) {
		isOpened = false;
		isPlanned = false;
		idleFrames = 0;
		Motion.stopTurning();
		game.level.disconnect();
		isLeaving = true;
		game.disconnect(new TitleScreen());
		isLeaving = false;
	}

	/** How fast shader packs that were prepared on the title screen are there, and how fast those for another dimension. */
	private static void planRehearsal() {
		for (int time = 0; time < 6; time++) {
			int pack = 1 - time % 2;
			Steps.add(() -> WorldClock.awaitWish(Rehearsal.select(pack)));
			Steps.add(() -> System.out.println("DUEL swap to %d %s".formatted(pack + 1, WorldClock.fulfilled())));
			Steps.add(() -> Steps.pause(2));
		}
		for (var dimension : List.of("the_nether", "overworld", "the_end", "overworld")) {
			Steps.add(() -> {
				command("execute in minecraft:" + dimension + " run tp @a 20 100 20 45 20");
				WorldClock.awaitWish(() -> Minecraft.getInstance().level.dimension().location().getPath().equals(dimension)
						&& Shading.isOn() && !Shading.isLoading());
			});
			Steps.add(() -> System.out.println("DUEL travel to %s %s".formatted(dimension, WorldClock.fulfilled())));
			Steps.add(() -> Steps.pause(2));
		}
	}

	static void command(String command) {
		var server = Minecraft.getInstance().getSingleplayerServer();
		if (server == null) {
			// A {@link Host} makes its guest an operator
			Minecraft.getInstance().getConnection().sendCommand(command);
			return;
		}
		server.execute(() -> server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command));
	}
}
