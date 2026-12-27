package de.raindancer118.damascium.duel;

import de.raindancer118.damascium.engine.MeshPrints;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.Minecraft;

/** Everything that is measured at one place with one render distance, as {@link Steps}. */
final class Scene {
	private static final int ROUNDS = Integer.getInteger("duel.rounds", 2);
	/** More seconds before anything is measured. Distant Horizons takes a while to build its world. */
	private static final int SETTLE = Integer.getInteger("duel.settle", 0);
	/** How often to build the whole world anew. The first times are slower, until Java has compiled everything. */
	private static final int REBUILDS = Integer.getInteger("duel.rebuilds", 1);
	private static final boolean COMPARES_MESHES = Boolean.getBoolean("duel.meshes");
	/** Slow enough for the server to make the land under the flight. */
	private static final double LOADING_SPEED = 12;

	/** Fingerprints of the meshes after the last rebuild. */
	private static final List<String> MESHES = new ArrayList<>();

	private final Minecraft game = Minecraft.getInstance();
	private final Spot spot;
	private final int distance;
	private final String key;
	/** The beginning of a command that is to run at the place. */
	private final String there;
	private final List<String> stage;

	Scene(Spot spot, int distance) {
		this.spot = spot;
		this.distance = distance;
		key = spot.name() + "/rd" + distance;
		there = "execute in " + Stage.world(spot.name()) + " positioned " + spot.x() + " 0 " + spot.z();
		stage = Stage.commands(spot.name(), spot.blockX(), spot.stageZ());
	}

	void plan() {
		travel();
		setTheStage();
		if (Reveal.WANTED != null) {
			Steps.add(() -> {
				Reveal.start(spot.name(), Output.FOLDER);
				Steps.waitUntil(now -> !Reveal.afterFrame());
			});
		} else if (Duel.PREPARE) {
			loadFlight();
		} else if (spot.name().equals("farm")) {
			Steps.add(() -> Steps.pause(5));
			for (int round = 0; round < ROUNDS; round++) {
				TickSprint.plan(key);
			}
			Steps.add(Scene::clearStage);
		} else {
			if (spot.name().equals("players")) {
				Steps.add(() -> Guests.invite(game.level, spot.blockX(), spot.stageZ()));
			}
			if (Quality.CHOICES.isEmpty()) {
				measureFrames();
			} else {
				Quality.CHOICES.forEach(this::measureChoice);
				if (!stage.isEmpty()) {
					Steps.add(Scene::clearStage);
				}
			}
		}
	}

	// Getting there

	private void travel() {
		Steps.add(() -> {
			Motion.land();
			if (game.options.renderDistance().get() != distance) {
				game.options.renderDistance().set(distance);
				// Otherwise the server keeps to what the file with the options says
				game.options.broadcastOptions();
			}
			Duel.command(there + " run tp @a ~ 250 ~");
			Steps.pause(5);
			LoadedChunks.awaitNearby(spot, 60);
		});
		if (distance > 32) {
			Steps.add(() -> LoadedChunks.awaitAll(120));
		}
	}

	private void setTheStage() {
		Steps.add(() -> {
			stage.forEach(Duel::command);
			var y = spot.height().startsWith("=") ? spot.height().substring(1) : "~" + spot.height();
			Duel.command(there + " positioned over motion_blocking run tp @a ~ " + y + " ~ " + spot.yaw() + " " + spot.pitch());
			var server = game.getSingleplayerServer();
			server.execute(() -> Loader.build(spot.name(), server, spot.blockX(), spot.blockZ()));
			Steps.pause(Duel.PREPARE ? 150 : SETTLE + (distance > 16 ? 12 : 6));
		});
		Steps.add(() -> {
			var server = game.getSingleplayerServer();
			server.execute(() -> Loader.start(spot.name(), server, spot.blockX(), spot.blockZ()));
			WorldClock.awaitWorld();
		});
		Steps.add(WorldClock::awaitHorizon);
		FarWait.plan(key);
		if (spot.name().startsWith("hull")) {
			Steps.add(() -> Hull.launch(spot.x(), game.player.getEyeY(), spot.z(), spot.yaw(), spot.pitch()));
		}
	}

	private static void clearStage() {
		Duel.command("kill @e[type=!player]");
		Duel.command("forceload remove all");
		Guests.sendHome(Minecraft.getInstance().level);
	}

	/** Has the server make and save the land that a measured flight will come by. */
	private void loadFlight() {
		if (spot.isFlight()) {
			Steps.add(() -> {
				Motion.takeOff(spot.withSpeed(LOADING_SPEED));
				Steps.pause(spot.speed() * (Measurement.seconds() + 1) / LOADING_SPEED + 5);
			});
			Steps.add(() -> Steps.pause(40));
		}
	}

	// What gets measured

	private void measureChoice(Quality.Choice choice) {
		var name = key + "/" + choice.name();
		Steps.add(() -> {
			choice.apply();
			WorldClock.start();
			if (choice.meshes()) {
				game.levelRenderer.allChanged();
			}
			WorldClock.awaitRebuild();
		});
		Steps.add(() -> {
			System.out.println("DUEL %-22s rebuild %s".formatted(name, WorldClock.costs()));
			System.out.println("DUEL " + name + " " + game.levelRenderer.getSectionStatistics());
			Output.screenshot(spot.name() + "-rd" + distance + "-" + choice.name());
			Motion.turn(spot.yaw());
			Measurement.begin(name, spot);
		});
		Steps.add(() -> Motion.stopTurning(spot));
	}

	private void measureFrames() {
		if (!spot.isFlight()) {
			for (int round = 0; round < REBUILDS; round++) {
				rebuild(round == 0, round == REBUILDS - 1);
			}
			Steps.add(WorldClock::awaitHorizon);
		}
		Steps.add(() -> {
			Breath.start();
			Steps.waitUntil(now -> Breath.isCaught());
		});
		if (Twin.WANTED == null) {
			for (int round = 0; round < ROUNDS; round++) {
				measureRound();
			}
		} else {
			for (int round = 0; round < 2 * ROUNDS; round++) {
				measureTwin(round % 2 == 0);
			}
			changeStage();
		}
		if (!spot.isFlight()) {
			takePictures();
		}
	}

	private void rebuild(boolean isFirst, boolean isLast) {
		Steps.add(() -> {
			if (isFirst) {
				Profile.begin();
			}
			WorldClock.start();
			WorldClock.beginRebuild();
			if (Timeline.WANTED) {
				Timeline.start();
			}
			game.levelRenderer.allChanged();
			WorldClock.awaitRebuild();
		});
		Steps.add(() -> {
			var text = WorldClock.costs() + WorldClock.frames("during");
			if (COMPARES_MESHES) {
				compareMeshes(isFirst, isLast);
			}
			System.out.println("DUEL %-22s rebuild %s".formatted(key, text));
			WorldClock.awaitBehindToo();
		});
		// Nobody stands there and waits until everything is done, but whoever measures the frames after it must not start earlier than
		// others
		Steps.add(() -> {
			WorldClock.endRebuild();
			System.out.println("DUEL %-22s behind the player %.2f s |%s".formatted(key, WorldClock.untilEverything(),
					WorldClock.frames("until then")));
			if (isLast) {
				Profile.end(key + "-rebuild");
			}
		});
		// Most only ever say that everything in view is built. Whoever turns around finds out about the rest
		Steps.add(() -> {
			Motion.look(spot.yaw() + 180);
			WorldClock.awaitWorld();
		});
		Steps.add(() -> {
			System.out.println("DUEL %-22s turned around %.2f s".formatted(key, WorldClock.untilEverything()));
			Motion.look(spot.yaw());
			WorldClock.awaitView();
		});
	}

	private void compareMeshes(boolean isFirst, boolean isLast) {
		var meshes = MeshPrints.all();
		if (!isFirst) {
			var before = Set.copyOf(MESHES);
			var changed = meshes.stream().filter(mesh -> !before.contains(mesh)).toList();
			System.out.println(
					"DUEL %-22s %d of %d meshes came out differently than last time %s".formatted(key, changed.size(), meshes.size(),
							changed.stream().limit(3).toList()));
		}
		MESHES.clear();
		MESHES.addAll(meshes);
		if (isLast) {
			Output.write(Output.file(key, "-meshes.txt"), meshes);
		}
	}

	private void measureRound() {
		Steps.add(() -> Measurement.begin(key, spot));
		// Nobody stands still while playing
		if (!spot.isFlight() && !Duel.PROOF) {
			Steps.add(() -> {
				Motion.turn(spot.yaw());
				Measurement.begin(key + "/turn", spot);
			});
			Steps.add(() -> Motion.stopTurning(spot));
		}
	}

	private void measureTwin(boolean isOn) {
		Steps.add(() -> switchTwin(isOn));
		Steps.add(() -> {
			if (Twin.TURNING && !spot.isFlight()) {
				Motion.turn(spot.yaw());
			}
			Measurement.begin(key + Twin.name(isOn), spot);
		});
		Steps.add(() -> Motion.stopTurning(spot));
	}

	private static void switchTwin(boolean isOn) {
		Twin.set(isOn);
		Steps.pause(0.5);
		if (Twin.isPack()) {
			WorldClock.start();
			WorldClock.awaitRebuild();
		}
	}

	/** What was remembered about the old things must not show up in the new picture. */
	private void changeStage() {
		var changes = Stage.changes(spot.name(), spot.blockX(), spot.stageZ());
		if (changes.isEmpty()) {
			return;
		}
		Steps.add(() -> switchTwin(true));
		Steps.add(() -> {
			changes.forEach(Duel::command);
			var server = game.getSingleplayerServer();
			server.execute(() -> Stage.open(server.overworld(), spot.blockX(), spot.stageZ()));
			Steps.pause(2);
		});
		Steps.add(WorldClock::awaitWorld);
	}

	// Pictures

	private void takePictures() {
		Steps.add(() -> {
			Duel.command("tick freeze");
			Steps.pause(1);
		});
		Steps.add(() -> {
			if (GpuCounter.WANTED) {
				Output.screenshot(spot.name() + "-rd" + distance + "-clouds");
			}
			// Clouds drift with the time since the launch, so they never match
			game.options.cloudStatus().set(CloudStatus.OFF);
			Steps.pause(0.5);
		});
		if (Twin.WANTED != null) {
			compareTwins();
		}
		var picture = spot.name() + "-rd" + distance;
		Steps.add(() -> Output.screenshot(picture));
		if (Upheaval.IS_WANTED) {
			Upheaval.plan(picture);
		}
		Steps.add(() -> {
			if (Boolean.getBoolean("duel.panorama")) {
				// Six pictures that never see the window
				var folder = Output.FOLDER.resolve(spot.name() + "-panorama").toFile();
				folder.mkdirs();
				game.grabPanoramixScreenshot(folder, 1024, 1024);
			}
			game.options.cloudStatus().set(CloudStatus.FANCY);
			if (Sides.WANTED) {
				System.out.println("DUEL " + key + " sides " + Sides.compare(game, distance));
			}
			Duel.command("tick unfreeze");
			if (Boolean.getBoolean("duel.listings")) {
				Listings.save(Output.FOLDER.resolve(spot.name() + "-listings"));
			}
			System.out.println("DUEL " + key + " memory " + Costs.memory(Output.file(key, "-heap.txt")) + ", "
					+ game.levelRenderer.getSectionStatistics());
			if (!stage.isEmpty()) {
				clearStage();
			}
		});
	}

	private void compareTwins() {
		Steps.add(() -> {
			// Enchantments shimmer with the clock
			game.options.glintSpeed().set(0.0);
			switchTwin(false);
		});
		Steps.add(() -> {
			Twin.shootOld();
			switchTwin(true);
		});
		Steps.add(() -> {
			Twin.shootNew();
			switchTwin(false);
		});
		Steps.add(() -> {
			Twin.compare(key, Output.FOLDER);
			Twin.set(true);
		});
	}
}
