package de.raindancer118.damascium.duel;

import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.engine.Rain;
import de.raindancer118.damascium.engine.RainProof;
import de.raindancer118.damascium.shading.Shading;
import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Consumer;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.GraphicsStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;

/**
 * How much time each value of each setting takes, for the bars next to the settings: tools/duel.sh prices damascium -Dduel.show=true
 * -Dduel.prices=true, with PACK= for those that need a shader pack, and with -Dduel.prices=crowd SETTINGS=batching=false for the last one.
 * The values take turns, so a card that gets warmer or slower does the same to all of them.
 */
final class Prices {
	private static final String GARDEN = "execute positioned 1300 200 1000 run ";
	private static final int ROUNDS = 3;
	private static final double SECONDS = 1.2;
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

	private static void command(String command) {
		Duel.command(GARDEN + command);
	}

	/** @param rebuild whether chunks have to be built again for it, then that is timed as well */
	@SafeVarargs
	private static <T> void compare(String name, boolean rebuild, Consumer<T> set, T... values) {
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

	private static void toggle(String name, boolean rebuild, Consumer<Boolean> set) {
		compare(name, rebuild, set, false, true);
		Show.step(0.3, () -> set.accept(true));
	}

	static void plan(Minecraft game) {
		var options = game.options;
		var own = Settings.get();
		Show.step(1, () -> {
			for (var rule : new String[] {"doDaylightCycle", "doWeatherCycle", "doMobSpawning", "doFireTick", "randomTickSpeed"}) {
				command("gamerule " + rule + (rule.startsWith("random") ? " 0" : " false"));
			}
			command("time set 6000");
			command("weather clear");
			command("gamemode creative @a");
			options.framerateLimit().set(260);
			options.enableVsync().set(false);
			options.pauseOnLostFocus = false;
			options.renderDistance().set(12);
		});
		Show.step(12, () -> {});
		Show.step(0, () -> Show.shoot("prices-landscape"));
		if (System.getProperty("duel.prices").equals("again")) {
			planAgain(game);
			return;
		}
		if (System.getProperty("duel.prices").equals("rain")) {
			planRain(own);
			return;
		}
		if (System.getProperty("duel.prices").equals("crowd")) {
			planCrowd(game, own, true);
			return;
		}
		if (!Shading.selected().isEmpty()) {
			compare("shaderResolution", false, value -> own.shaderResolution = value, 50, 65, 80, 100);
			Show.step(1, () -> own.shaderResolution = 100);
			compare("shadowDistance", false, value -> own.shadowDistance = value, 0, 2, 4, 8, 33);
			return;
		}
		compare("renderDistance", true, value -> options.renderDistance().set(value), 2, 4, 8, 12, 16);
		Show.step(4, () -> options.renderDistance().set(12));
		compare("simulationDistance", false, value -> options.simulationDistance().set(value), 5, 8, 12, 16);
		Show.step(1, () -> options.simulationDistance().set(8));
		compare("renderer", true, value -> own.renderer = value, true, false);
		Show.step(4, () -> {
			own.renderer = true;
			game.levelRenderer.allChanged();
		});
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
		for (var kind : List.<Consumer<Boolean>>of(value -> own.movingWater = value, value -> own.movingLava = value,
				value -> own.movingFire = value, value -> own.movingPortals = value, value -> own.movingSculk = value,
				value -> own.movingBlocks = value)) {
			Show.step(0, () -> kind.accept(false));
		}
		compare("movingWater", false, value -> own.movingWater = value, false, true);
		Show.step(0, () -> own.movingWater = false);
		compare("movingLava", false, value -> own.movingLava = value, false, true);
		Show.step(0, () -> own.movingLava = false);
		compare("movingFire", false, value -> own.movingFire = value, false, true);
		Show.step(0, () -> own.movingFire = false);
		compare("movingPortals", false, value -> own.movingPortals = value, false, true);
		Show.step(0, () -> own.movingPortals = false);
		compare("movingSculk", false, value -> own.movingSculk = value, false, true);
		Show.step(0, () -> own.movingSculk = false);
		compare("movingBlocks", false, value -> own.movingBlocks = value, false, true);
		Show.step(0, () -> own.movingWater = own.movingLava = own.movingFire = own.movingPortals = own.movingSculk = true);
		planNight(own);
		planRain(own);
		planCrowd(game, own, false);
		planParticles(game, own);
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
				((com.sun.management.OperatingSystemMXBean) ManagementFactory.getOperatingSystemMXBean()).getProcessCpuTime() / 1e6));
		for (var collector : ManagementFactory.getGarbageCollectorMXBeans()) {
			all.append(", ").append(collector.getName()).append(' ').append(collector.getCollectionCount()).append(' ')
					.append(collector.getCollectionTime()).append(" ms");
		}
		return all.toString();
	}

	private static void planNight(Settings own) {
		Show.step(3, () -> {
			command("time set 14000");
			Duel.command("execute as @a at @s run tp @s ~ ~ ~ -90 -10");
		});
		toggle("moon", false, value -> own.moon = value);
		toggle("stars", false, value -> own.stars = value);
		Show.step(3, () -> command("time set 1000"));
		toggle("sun", false, value -> own.sun = value);
		Show.step(2, () -> {
			command("time set 6000");
			Duel.command("execute as @a at @s run tp @s ~ ~ ~ 135 8");
		});
	}

	private static void planRain(Settings own) {
		Show.step(9, () -> command("weather rain"));
		if (RainProof.WANTED) {
			proveRain();
			return;
		}
		toggle("rain", false, value -> own.rain = value);
		toggle("streaks", false, value -> Rain.on = value);
		compare("rainReach", false, value -> own.rainReach = value, 1, 2);
		Show.step(0, () -> own.rainReach = 0);
		toggle("rainSplashes", false, value -> own.rainSplashes = value);
		Show.step(9, () -> command("weather clear"));
	}

	/** Looks around in rain and then in snow, while every picture is drawn both ways. */
	private static void proveRain() {
		for (var weather : new String[] {"rain", "snow"}) {
			if (weather.equals("snow")) {
				Show.step(4, () -> {
					command("gamerule commandModificationBlockLimit 10000000");
					command("fillbiome ~-24 ~-24 ~-24 ~24 ~40 ~24 minecraft:snowy_plains");
				});
			}
			for (var look : new String[] {"135 8", "20 -40", "250 60", "300 0"}) {
				Show.step(4, () -> Duel.command("execute as @a at @s run tp @s ~0.3 ~ ~0.7 " + look));
				Show.step(0, () -> Show.shoot("proof-" + weather + "-" + look.replace(' ', '-')));
			}
		}
	}

	/** A room with a lot of everything, as in a hall of a base */
	private static void planCrowd(Minecraft game, Settings own, boolean isShort) {
		var options = game.options;
		Show.step(6, () -> command("tp @a ~0.5 ~ ~0.5 0 5"));
		Show.step(2, () -> {
			command("fill ~-12 ~-1 ~-3 ~12 ~-1 ~26 minecraft:smooth_stone");
			command("fill ~-12 ~ ~26 ~12 ~12 ~26 minecraft:white_concrete");
			command("fill ~-12 ~ ~-3 ~-12 ~12 ~26 minecraft:white_concrete");
			command("fill ~12 ~ ~-3 ~12 ~12 ~26 minecraft:white_concrete");
			for (int i = 0; i < 100; i++) {
				command("summon minecraft:item_frame ~%d ~%d ~25 {Facing:2b,Fixed:1b,Item:{id:\"minecraft:%s\",count:1}}"
						.formatted(i % 20 - 10, i / 20, i % 2 == 0 ? "diamond" : "oak_stairs"));
			}
			for (int i = 0; i < 40; i++) {
				command("summon minecraft:painting ~%d ~%d ~25 {facing:2b,variant:\"minecraft:kebab\"}".formatted(i % 20 - 10, 6 + i / 20));
				command("summon minecraft:armor_stand ~%d ~ ~%d {NoGravity:1b,ArmorItems:[{},{},{id:\"minecraft:diamond_chestplate\",count:1},{id:\"minecraft:diamond_helmet\",count:1}]}"
						.formatted(i % 20 - 10, 20 + i / 20 * 2));
				command("setblock ~%d ~ ~%d minecraft:enchanting_table".formatted(i % 20 - 10, 16 + i / 20 * 2));
				command("summon minecraft:pig ~%d ~ ~%d {NoAI:1b,Silent:1b}".formatted(i % 20 - 10, 8 + i / 20 * 3));
				command("summon minecraft:chicken ~%d ~ ~%d {NoAI:1b,Silent:1b}".formatted(i % 20 - 10, 9 + i / 20 * 3));
			}
			for (int i = 0; i < 6; i++) {
				command("fill ~%d ~-3 ~29 ~%d ~-3 ~31 minecraft:iron_block".formatted(4 * i - 12, 4 * i - 10));
				command("setblock ~%d ~-2 ~30 minecraft:beacon".formatted(4 * i - 11));
			}
		});
		Show.step(12, () -> {});
		Show.step(0, () -> Show.shoot("prices-crowd"));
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
		Show.step(2, () -> command("fill ~-12 ~ ~4 ~12 ~12 ~4 minecraft:white_concrete"));
		toggle("hiddenMobs", false, value -> own.hiddenMobs = value);
		Show.step(2, () -> command("fill ~-12 ~ ~4 ~12 ~12 ~4 minecraft:air"));
	}

	private static void planParticles(Minecraft game, Settings own) {
		var options = game.options;
		Show.step(4, () -> {
			for (int i = 0; i < 40; i++) {
				command("setblock ~%d ~ ~%d minecraft:campfire".formatted(i % 20 - 10, 5 + i / 20));
				command("setblock ~%d ~ ~7 minecraft:torch".formatted(i % 20 - 10));
			}
		});
		Show.step(0, () -> Show.shoot("prices-particles"));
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
