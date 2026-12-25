package de.raindancer118.damascium.duel;

import com.sun.management.OperatingSystemMXBean;
import de.raindancer118.damascium.Atmosphere;
import de.raindancer118.damascium.Preset;
import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.effects.Effects;
import de.raindancer118.damascium.effects.Living;
import de.raindancer118.damascium.engine.Rain;
import de.raindancer118.damascium.engine.RainProof;
import de.raindancer118.damascium.looks.BlockLooks;
import de.raindancer118.damascium.shading.Shading;
import de.raindancer118.damascium.ui.PresetOptions;
import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.GraphicsStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.ParticleStatus;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;

/**
 * How much time each value of each setting takes, for the bars next to the settings: tools/duel.sh prices damascium -Dduel.show=true
 * -Dduel.prices=true, with PACK= for those that need a shader pack, and with -Dduel.prices=crowd SETTINGS=batching=false for the last one.
 * {@code -Dduel.prices=living} is about the living world, see {@link Terrarium}. {@code -Dduel.prices=land} with SETTINGS=horizon=128 is
 * about far terrain, see {@link FarLooks}, and {@code -Dduel.prices=comfort} about the camera and the interface,
 * {@code -Dduel.prices=atmosphere} about {@link Atmosphere} and {@code -Dduel.prices=looks} about the shapes of blocks. The values take
 * turns, so a card that gets warmer or slower does the same to all of them.
 */
final class Prices {
	/** More of them find the best one even while somebody else uses the machine: -Dduel.rounds=12. */
	private static final int ROUNDS = Integer.getInteger("duel.rounds", 3);
	private static final double SECONDS = 1.2;
	private static final int LEAST_PICTURES = 20;
	/** Milliseconds. */
	private static final double LEAST_PART = 0.03;
	/** Names of settings, -Dduel.only=sky,fog leaves out all others. */
	private static final Set<String> ONLY = Set.of(System.getProperty("duel.only", "").split(","));
	private static final List<Double> TIMES = new ArrayList<>();
	private static final Stopwatch BUILDING = new Stopwatch();
	private static boolean sampling;
	private static boolean building;
	private static long last;
	private static Runnable everyFrame = () -> {};

	private Prices() {}

	static void frame(long now) {
		if (sampling) {
			TIMES.add((now - last) / 1e6);
		}
		last = now;
		if (building) {
			BUILDING.frame(now, !Minecraft.getInstance().levelRenderer.hasRenderedAllSections());
		}
		everyFrame.run();
	}

	/** @param rebuild whether chunks have to be built again for it, then that is timed as well */
	@SafeVarargs
	static <T> void compare(String name, boolean rebuild, Consumer<T> set, T... values) {
		if (!ONLY.contains("") && !ONLY.contains(name)) {
			return;
		}
		var game = Minecraft.getInstance();
		for (int round = 0; round < ROUNDS; round++) {
			for (var value : values) {
				Show.step(rebuild ? 0.2 : 0.4, () -> {
					set.accept(value);
					if (rebuild) {
						BUILDING.start(System.nanoTime());
						building = true;
						game.levelRenderer.allChanged();
					}
				});
				if (rebuild) {
					Show.await(() -> game.levelRenderer.hasRenderedAllSections());
					Show.step(0.5, () -> {});
				}
				Show.step(0, Breath::start);
				Show.await(Breath::isCaught);
				Show.step(SECONDS, () -> {
					TIMES.clear();
					sampling = true;
				});
				Show.step(0, () -> {
					sampling = false;
					building = false;
					var sorted = TIMES.stream().sorted().toList();
					System.out.printf(Locale.ROOT, "PRICE %s %s: mean %.3f ms, middle %.3f ms, worst hundredth %.2f ms, tick %.2f ms%s%n",
							name, value, TIMES.stream().mapToDouble(d -> d).average().orElse(0), Quantile.ofSorted(sorted, .5),
							Quantile.ofSorted(sorted, .99),
							game.getSingleplayerServer().getAverageTickTimeNanos() / 1e6,
							rebuild ? String.format(Locale.ROOT, ", built in %.3f s", BUILDING.seconds()) : "");
				});
			}
		}
	}

	/** For what has to come up first. Tells what a tick of the living world takes as well. */
	@SafeVarargs
	static <T> void compareSlowly(String name, Consumer<T> set, T... values) {
		if (!ONLY.contains("") && !ONLY.contains(name)) {
			return;
		}
		for (int round = 0; round < ROUNDS; round++) {
			for (var value : values) {
				Show.step(9, () -> set.accept(value));
				Show.step(0, Breath::start);
				Show.await(Breath::isCaught);
				Show.step(SECONDS, () -> {
					TIMES.clear();
					sampling = true;
				});
				int now = round;
				Show.step(0, () -> {
					sampling = false;
					var sorted = TIMES.stream().sorted().toList();
					System.out.printf(Locale.ROOT,
							"PRICE %s %s: mean %.3f ms, middle %.3f ms, worst hundredth %.2f ms, tick %.3f ms | %s%n", name,
							nameOf(value), TIMES.stream().mapToDouble(d -> d).average().orElse(0), Quantile.ofSorted(sorted, .5),
							Quantile.ofSorted(sorted, .99),
							Effects.millisPerTick(), Effects.describe());
					if (now == 0) {
						Output.screenshot("price-" + name + "-" + nameOf(value));
					}
				});
			}
		}
	}

	private static String nameOf(Object value) {
		return value instanceof Living living ? living.equals(Living.NONE) ? "NONE" : living.equals(Living.SOME) ? "SOME" : "ALL"
				: value.toString();
	}

	/** Of the picture as it is, with its largest parts. */
	static void time(String name) {
		Show.step(0, Breath::start);
		Show.await(Breath::isCaught);
		Show.step(SECONDS, () -> {
			GpuTimer.reset();
			TIMES.clear();
			sampling = true;
		});
		Show.await(() -> TIMES.size() >= LEAST_PICTURES);
		Show.step(0, () -> {
			sampling = false;
			var parts = GpuTimer.perFrame().entrySet().stream().filter(part -> part.getValue() >= LEAST_PART)
					.sorted(Map.Entry.<String, Double>comparingByValue().reversed())
					.map(part -> String.format(Locale.ROOT, "%s %.2f", part.getKey(), part.getValue())).collect(Collectors.joining(", "));
			System.out.printf(Locale.ROOT, "PRICE %s: middle %.3f ms | %s%n", name, Quantile.ofSorted(TIMES.stream().sorted().toList(), .5),
					parts);
		});
	}

	private static void toggle(String name, boolean rebuild, Consumer<Boolean> set) {
		compare(name, rebuild, set, false, true);
		Show.step(0.3, () -> set.accept(true));
	}

	static void plan(Minecraft game) {
		var options = game.options;
		var own = Settings.get();
		Show.step(1, () -> {
			Garden.calmDown();
			options.framerateLimit().set(260);
			options.enableVsync().set(false);
			options.pauseOnLostFocus = false;
			options.renderDistance().set(12);
		});
		Show.step(12, () -> {});
		Show.step(0, () -> Output.screenshot("prices-landscape"));
		switch (System.getProperty("duel.prices")) {
			case "again" -> planAgain(game);
			case "rain" -> planRain(own);
			case "land" -> FarLooks.planPrices(own);
			case "living" -> Terrarium.prices();
			case "crowd" -> planCrowd(game, own, true);
			case "comfort" -> planComfort(game, own);
			case "atmosphere" -> planAtmosphere(own);
			case "looks" -> planLooks(own);
			case "presets" -> planPresets(own);
			default -> {
				if (Shading.selected().isEmpty()) {
					planDistances(game, own);
					planLandscape(options, own);
					planMovingTextures(own);
					planNight(own);
					planRain(own);
					planCrowd(game, own, false);
					planParticles(game, own);
				} else {
					planShaders(own);
				}
			}
		}
	}

	/** With all that belongs to them, the render distance as well. */
	private static void planPresets(Settings own) {
		compare("preset", true, preset -> PresetOptions.apply(preset, own), Preset.MINECRAFT, Preset.POTATO, Preset.TOASTER,
				Preset.INTEGRATED, Preset.DEDICATED);
		Show.step(1, () -> PresetOptions.apply(Preset.OWN, own));
	}

	/** Shapes of blocks. SPOTS with the first place in front of many trees. */
	private static void planLooks(Settings own) {
		var looks = new LinkedHashMap<String, Consumer<Boolean>>();
		looks.put("bushyLeaves", value -> own.bushyLeaves = value);
		looks.put("fullCrops", value -> own.cropShape = value ? 1 : 0);
		looks.put("solidCrops", value -> own.cropShape = value ? 2 : 0);
		looks.put("fullPetals", value -> own.fullPetals = value);
		looks.put("fluffyWool", value -> own.fluffyWool = value);
		looks.put("redstoneSigns", value -> own.redstoneSigns = value);
		looks.forEach((name, set) -> {
			compare(name, true, set.andThen(value -> BlockLooks.update()), false, true);
			Show.step(1, () -> {
				Output.screenshot("price-" + name);
				set.accept(false);
				BlockLooks.update();
			});
		});
	}

	/** Without a shader pack. SPOTS with the first place at a coast, for the water. */
	private static void planAtmosphere(Settings own) {
		compareSoon("atmosphere", value -> (value.equals("NONE") ? Atmosphere.NONE
				: value.equals("SOFT") ? Atmosphere.SOFT
						: Atmosphere.FULL)
				.apply(own), "NONE", "SOFT", "FULL");
		Show.step(0, () -> Atmosphere.NONE.apply(own));
		var day = new LinkedHashMap<String, Consumer<Integer>>();
		day.put("sunlight", value -> own.sunlight = value);
		day.put("cloudShade", value -> own.cloudShade = value);
		day.put("sunHaze", value -> own.sunHaze = value);
		day.put("waterMirror", value -> own.waterMirror = value);
		day.put("plantSway", value -> own.plantSway = value);
		day.put("bloom", value -> own.bloom = value);
		day.put("vividness", value -> own.vividness = value);
		day.forEach((name, set) -> {
			compareSoon(name, set, 0, 100);
			Show.step(0, () -> set.accept(0));
		});
		Show.step(3, () -> {
			// A night with northern lights
			Garden.command("time set 186000");
			Garden.command("item replace entity @p weapon.mainhand with torch");
		});
		var night = new LinkedHashMap<String, Consumer<Integer>>();
		night.put("heldLight", value -> own.heldLight = value);
		night.put("auroras", value -> own.auroras = value);
		night.put("glowingSea", value -> own.glowingSea = value);
		night.forEach((name, set) -> {
			compareSoon(name, set, 0, name.equals("heldLight") || name.equals("auroras") ? 2 : 100);
			Show.step(0, () -> set.accept(0));
		});
	}

	/** Programs are made in the first picture, that must not count. */
	@SafeVarargs
	private static <T> void compareSoon(String name, Consumer<T> set, T... values) {
		for (var value : values) {
			Show.step(1, () -> set.accept(value));
		}
		compare(name, false, set, values);
	}

	private static void planComfort(Minecraft game, Settings own) {
		Show.step(4, () -> {
			game.options.hideGui = false;
			game.gui.getChat().clearMessages(false);
			// Without mobs everybody gets well at once
			Garden.command("difficulty easy");
			Garden.command("gamerule naturalRegeneration false");
			Garden.command("gamerule doMobSpawning false");
			Garden.command("fill ~-8 ~-1 ~-8 ~8 ~-1 ~8 minecraft:smooth_stone");
			Garden.command("tp @a ~0.5 ~ ~0.5 135 8");
			Garden.command("gamemode survival @a");
			Garden.command("damage @p 15 minecraft:magic");
		});
		Show.step(0, () -> Output.screenshot("prices-comfort"));
		compare("nightEyes", false, value -> own.nightEyes = value, 0, 60);
		Show.step(0, () -> own.nightEyes = 0);
		compare("idleBreath", false, value -> own.idleBreath = value, 0, 100);
		Show.step(0, () -> own.idleBreath = 0);
		compare("lowHealth", false, value -> own.lowHealth = value, 0, 50, 100);
		Show.step(0, () -> own.lowHealth = 0);
		compare("crosshair", false, value -> own.crosshair = value, 0, 1, 5);
		Show.step(0, () -> own.crosshair = 0);
		Show.step(0, () -> Motion.spin(60));
		compare("cameraLean", false, value -> own.cameraLean = value, 0, 100);
		Show.step(0, () -> {
			Motion.spin(0);
			own.cameraLean = 0;
		});
	}

	private static void planShaders(Settings own) {
		compare("shaderResolution", false, value -> own.shaderResolution = value, 50, 65, 80, 100);
		Show.step(1, () -> own.shaderResolution = 100);
		compare("shadowDistance", false, value -> own.shadowDistance = value, 0, 2, 4, 8, 33);
	}

	private static void planDistances(Minecraft game, Settings own) {
		var options = game.options;
		compare("renderDistance", true, value -> options.renderDistance().set(value), 2, 4, 8, 12, 16);
		Show.step(4, () -> options.renderDistance().set(12));
		compare("simulationDistance", false, value -> options.simulationDistance().set(value), 5, 8, 12, 16);
		Show.step(1, () -> options.simulationDistance().set(8));
		compare("renderer", true, value -> own.renderer = value, true, false);
		Show.step(4, () -> {
			own.renderer = true;
			game.levelRenderer.allChanged();
		});
	}

	private static void planLandscape(Options options, Settings own) {
		compare("clouds", false, value -> options.cloudStatus().set(value), CloudStatus.OFF, CloudStatus.FAST, CloudStatus.FANCY);
		compare("graphics", true, value -> options.graphicsMode().set(value), GraphicsStatus.FAST, GraphicsStatus.FANCY,
				GraphicsStatus.FABULOUS);
		Show.step(1, () -> options.graphicsMode().set(GraphicsStatus.FANCY));
		compare("leaves", true, value -> own.leaves = value, 1, 2);
		Show.step(0, () -> own.leaves = 0);
		toggle("smoothLight", true, value -> options.ambientOcclusion().set(value));
		compare("biomeBlend", true, value -> options.biomeBlendRadius().set(value), 0, 2, 4, 7);
		Show.step(0, () -> options.biomeBlendRadius().set(2));
		compare("leafDistance", true, value -> own.leafDistance = value, 0, 4, 8, 33);
		toggle("biomeColors", true, value -> own.biomeColors = value);
		toggle("sky", false, value -> own.sky = value);
		toggle("fog", false, value -> own.fog = value);
		toggle("vignette", false, value -> own.vignette = value);
		toggle("skyColors", false, value -> own.skyColors = value);
		toggle("animations", false, value -> own.animations = value);
	}

	/** One kind after the other, while all others stand still. */
	private static void planMovingTextures(Settings own) {
		var kinds = new LinkedHashMap<String, Consumer<Boolean>>();
		kinds.put("movingWater", value -> own.movingWater = value);
		kinds.put("movingLava", value -> own.movingLava = value);
		kinds.put("movingFire", value -> own.movingFire = value);
		kinds.put("movingPortals", value -> own.movingPortals = value);
		kinds.put("movingSculk", value -> own.movingSculk = value);
		kinds.put("movingBlocks", value -> own.movingBlocks = value);
		Show.step(0, () -> kinds.values().forEach(kind -> kind.accept(false)));
		kinds.forEach((name, kind) -> {
			compare(name, false, kind, false, true);
			Show.step(0, () -> kind.accept(false));
		});
		Show.step(0, () -> kinds.values().forEach(kind -> kind.accept(true)));
	}

	/** Whether the picture is as fast as before after building everything anew, again and again. */
	private static void planAgain(Minecraft game) {
		var before = new HashMap<Long, Long>();
		var threads = ManagementFactory.getThreadMXBean();
		for (int round = 0; round < 16; round++) {
			int number = round;
			Show.step(0.2, () -> game.levelRenderer.allChanged());
			Show.await(() -> game.levelRenderer.hasRenderedAllSections());
			Show.step(1, () -> {});
			Show.step(SECONDS, () -> {
				TIMES.clear();
				sampling = true;
				for (long id : threads.getAllThreadIds()) {
					before.put(id, threads.getThreadCpuTime(id));
				}
				System.out.println("AGAIN " + number + " from " + game.levelRenderer.getSectionStatistics() + ", " + collections());
			});
			Show.step(0, () -> {
				sampling = false;
				var sorted = TIMES.stream().sorted().toList();
				System.out.printf(Locale.ROOT, "AGAIN %d: middle %.3f ms, worst hundredth %.2f ms, %s, %s%n", number,
						Quantile.ofSorted(sorted, .5),
						Quantile.ofSorted(sorted, .99), game.levelRenderer.getSectionStatistics(), collections());
				var busy = new TreeMap<Long, String>(Comparator.reverseOrder());
				for (long id : threads.getAllThreadIds()) {
					var info = threads.getThreadInfo(id);
					if (info != null) {
						busy.put(threads.getThreadCpuTime(id) - before.getOrDefault(id, 0L), info.getThreadName());
					}
				}
				busy.entrySet().stream().limit(7).forEach(
						one -> System.out.printf(Locale.ROOT, "AGAIN %d   %6.0f ms %s%n", number, one.getKey() / 1e6, one.getValue()));
			});
		}
	}

	private static String collections() {
		var all = new StringBuilder(String.format(Locale.ROOT, "process %.0f ms",
				((OperatingSystemMXBean) ManagementFactory.getOperatingSystemMXBean()).getProcessCpuTime() / 1e6));
		for (var collector : ManagementFactory.getGarbageCollectorMXBeans()) {
			all.append(", ").append(collector.getName()).append(' ').append(collector.getCollectionCount()).append(' ')
					.append(collector.getCollectionTime()).append(" ms");
		}
		return all.toString();
	}

	private static void planNight(Settings own) {
		Show.step(3, () -> {
			Garden.command("time set 14000");
			Duel.command("execute as @a at @s run tp @s ~ ~ ~ -90 -10");
		});
		toggle("moon", false, value -> own.moon = value);
		toggle("stars", false, value -> own.stars = value);
		Show.step(3, () -> Garden.command("time set 1000"));
		toggle("sun", false, value -> own.sun = value);
		Show.step(2, () -> {
			Garden.command("time set 6000");
			Duel.command("execute as @a at @s run tp @s ~ ~ ~ 135 8");
		});
	}

	private static void planRain(Settings own) {
		Show.step(9, () -> Garden.command("weather rain"));
		if (RainProof.WANTED) {
			proveRain();
			return;
		}
		toggle("rain", false, value -> own.rain = value);
		toggle("streaks", false, value -> Rain.on = value);
		compare("rainReach", false, value -> own.rainReach = value, 1, 2);
		Show.step(0, () -> own.rainReach = 0);
		toggle("rainSplashes", false, value -> own.rainSplashes = value);
		Show.step(9, () -> Garden.command("weather clear"));
	}

	/** Looks around in rain and then in snow, while every picture is drawn both ways. */
	private static void proveRain() {
		for (var weather : new String[] {"rain", "snow"}) {
			if (weather.equals("snow")) {
				Show.step(4, () -> {
					Garden.command("gamerule commandModificationBlockLimit 10000000");
					Garden.command("fillbiome ~-24 ~-24 ~-24 ~24 ~40 ~24 minecraft:snowy_plains");
				});
			}
			for (var look : new String[] {"135 8", "20 -40", "250 60", "300 0"}) {
				Show.step(4, () -> Duel.command("execute as @a at @s run tp @s ~0.3 ~ ~0.7 " + look));
				Show.step(0, () -> Output.screenshot("proof-" + weather + "-" + look.replace(' ', '-')));
			}
		}
	}

	private static void planCrowd(Minecraft game, Settings own, boolean isShort) {
		var options = game.options;
		Show.step(6, () -> Garden.command("tp @a ~0.5 ~ ~0.5 0 5"));
		Show.step(2, Prices::buildHall);
		Show.step(12, () -> {});
		Show.step(0, () -> Output.screenshot("prices-crowd"));
		// Only chosen at the start, so the other one is another run with -Dduel.prices=crowd
		compare("batching", false, value -> {}, own.batching);
		if (isShort) {
			return;
		}
		toggle("itemFrames", false, value -> own.itemFrames = value);
		toggle("paintings", false, value -> own.paintings = value);
		toggle("armorStands", false, value -> own.armorStands = value);
		toggle("beaconBeams", false, value -> own.beaconBeams = value);
		toggle("enchantingBooks", false, value -> own.enchantingBooks = value);
		toggle("entityShadows", false, value -> options.entityShadows().set(value));
		compare("nearbyThings", false, value -> own.nearbyThings = value, 25, 50, 75, 100);
		Show.step(0, () -> own.nearbyThings = 100);
		compare("entityDistance", false, value -> options.entityDistanceScaling().set(value), 0.5, 1.0, 2.0, 5.0);
		Show.step(0, () -> options.entityDistanceScaling().set(1.0));
		// Behind a wall
		Show.step(2, () -> Garden.command("fill ~-12 ~ ~4 ~12 ~12 ~4 minecraft:white_concrete"));
		toggle("hiddenMobs", false, value -> own.hiddenMobs = value);
		Show.step(2, () -> Garden.command("fill ~-12 ~ ~4 ~12 ~12 ~4 minecraft:air"));
	}

	/** A room with a lot of everything, as in a hall of a base. */
	private static void buildHall() {
		Garden.command("fill ~-12 ~-1 ~-3 ~12 ~-1 ~26 minecraft:smooth_stone");
		Garden.command("fill ~-12 ~ ~26 ~12 ~12 ~26 minecraft:white_concrete");
		Garden.command("fill ~-12 ~ ~-3 ~-12 ~12 ~26 minecraft:white_concrete");
		Garden.command("fill ~12 ~ ~-3 ~12 ~12 ~26 minecraft:white_concrete");
		for (int i = 0; i < 100; i++) {
			Garden.command("summon minecraft:item_frame ~%d ~%d ~25 {Facing:2b,Fixed:1b,Item:{id:\"minecraft:%s\",count:1}}"
					.formatted(i % 20 - 10, i / 20, i % 2 == 0 ? "diamond" : "oak_stairs"));
		}
		for (int i = 0; i < 40; i++) {
			Garden.command(
					"summon minecraft:painting ~%d ~%d ~25 {facing:2b,variant:\"minecraft:kebab\"}".formatted(i % 20 - 10, 6 + i / 20));
			Garden.command(
					"summon minecraft:armor_stand ~%d ~ ~%d {NoGravity:1b,ArmorItems:[{},{},{id:\"minecraft:diamond_chestplate\",count:1},{id:\"minecraft:diamond_helmet\",count:1}]}"
							.formatted(i % 20 - 10, 20 + i / 20 * 2));
			Garden.command("setblock ~%d ~ ~%d minecraft:enchanting_table".formatted(i % 20 - 10, 16 + i / 20 * 2));
			Garden.command("summon minecraft:pig ~%d ~ ~%d {NoAI:1b,Silent:1b}".formatted(i % 20 - 10, 8 + i / 20 * 3));
			Garden.command("summon minecraft:chicken ~%d ~ ~%d {NoAI:1b,Silent:1b}".formatted(i % 20 - 10, 9 + i / 20 * 3));
		}
		for (int i = 0; i < 6; i++) {
			Garden.command("fill ~%d ~-3 ~29 ~%d ~-3 ~31 minecraft:iron_block".formatted(4 * i - 12, 4 * i - 10));
			Garden.command("setblock ~%d ~-2 ~30 minecraft:beacon".formatted(4 * i - 11));
		}
	}

	private static void planParticles(Minecraft game, Settings own) {
		var options = game.options;
		Show.step(4, () -> {
			for (int i = 0; i < 40; i++) {
				Garden.command("setblock ~%d ~ ~%d minecraft:campfire".formatted(i % 20 - 10, 5 + i / 20));
				Garden.command("setblock ~%d ~ ~7 minecraft:torch".formatted(i % 20 - 10));
			}
		});
		Show.step(0, () -> Output.screenshot("prices-particles"));
		compare("particles", false, value -> options.particles().set(value), ParticleStatus.MINIMAL, ParticleStatus.DECREASED,
				ParticleStatus.ALL);
		toggle("anyParticles", false, value -> {
			own.anyParticles = value;
			game.particleEngine.setLevel(game.level);
		});
		var place = new BlockPos(1300, 200, 1004);
		int[] frame = {0};
		// About as often as somebody with a good pickaxe
		Show.step(0, () -> everyFrame = () -> {
			if (frame[0]++ % 100 == 0) {
				game.particleEngine.destroy(place, Blocks.STONE.defaultBlockState());
			}
		});
		toggle("brokenBlocks", false, value -> own.brokenBlocks = value);
		Show.step(0, () -> everyFrame = () -> {});
	}
}
