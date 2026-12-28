package de.raindancer118.damascium.duel;

import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.effects.Effects;
import de.raindancer118.damascium.effects.Living;
import java.util.List;
import java.util.function.Consumer;

/**
 * A small world in the air that has something for every effect of the living world, to look at with {@link Studio} and to measure:
 * SETTINGS=pollen=true tools/duel.sh living damascium -Dduel.show=true -Dduel.prices=living. All places are relative to the {@link Garden}.
 */
final class Terrarium {
	private static final List<String> GROUND = List.of(
			"gamerule commandModificationBlockLimit 10000000",
			"fillbiome ~-28 ~-40 ~-28 ~24 ~40 ~24 minecraft:forest",
			"fillbiome ~28 ~-8 ~-28 ~68 ~40 ~24 minecraft:desert",
			"fill ~-24 ~-1 ~-24 ~24 ~-1 ~24 minecraft:grass_block",
			"fill ~-24 ~-5 ~-24 ~24 ~-2 ~24 minecraft:dirt",
			"fill ~28 ~-3 ~-24 ~66 ~-3 ~24 minecraft:sandstone",
			"fill ~28 ~-2 ~-24 ~66 ~-1 ~24 minecraft:sand",
			"fill ~40 ~ ~-6 ~44 ~2 ~-2 minecraft:sandstone",
			"fill ~-6 ~ ~-10 ~6 ~ ~-2 minecraft:short_grass",
			"fill ~-4 ~ ~-8 ~-1 ~ ~-5 minecraft:poppy",
			"fill ~1 ~ ~-7 ~4 ~ ~-4 minecraft:dandelion");
	private static final List<String> TREES = List.of(
			"place feature minecraft:cherry ~-18 ~ ~-16",
			"place feature minecraft:oak ~-9 ~ ~-17",
			"place feature minecraft:birch ~-2 ~ ~-18",
			"place feature minecraft:spruce ~6 ~ ~-17",
			"place feature minecraft:dark_oak ~14 ~ ~-17",
			"place feature minecraft:azalea_tree ~20 ~ ~-9");
	private static final List<String> WATER = List.of(
			"fill ~-22 ~-4 ~2 ~-6 ~-1 ~19 minecraft:stone",
			"fill ~-21 ~-3 ~3 ~-7 ~-1 ~18 minecraft:water",
			"fill ~-18 ~-1 ~19 ~-10 ~9 ~20 minecraft:stone",
			"fill ~-16 ~9 ~18 ~-12 ~9 ~18 minecraft:water",
			"setblock ~-17 ~9 ~18 minecraft:stone",
			"setblock ~-11 ~9 ~18 minecraft:stone",
			"fill ~-17 ~9 ~17 ~-11 ~9 ~17 minecraft:stone");
	private static final List<String> HOUSE = List.of(
			"fill ~8 ~ ~4 ~18 ~4 ~12 minecraft:oak_planks hollow",
			"fill ~7 ~5 ~3 ~19 ~5 ~13 minecraft:spruce_slab",
			"fill ~8 ~5 ~4 ~18 ~5 ~12 minecraft:spruce_planks",
			"setblock ~12 ~ ~4 minecraft:oak_door[half=lower,facing=south]",
			"setblock ~12 ~1 ~4 minecraft:oak_door[half=upper,facing=south]",
			"setblock ~13 ~ ~4 minecraft:oak_door[half=lower,facing=south,hinge=right]",
			"setblock ~13 ~1 ~4 minecraft:oak_door[half=upper,facing=south,hinge=right]",
			"setblock ~10 ~1 ~4 minecraft:oak_trapdoor[facing=north,half=bottom]",
			"fill ~20 ~ ~4 ~24 ~ ~4 minecraft:oak_fence",
			"setblock ~22 ~ ~4 minecraft:oak_fence_gate[facing=south]",
			"setblock ~9 ~4 ~3 minecraft:lantern[hanging=true]",
			"setblock ~16 ~4 ~3 minecraft:soul_lantern[hanging=true]",
			"setblock ~15 ~3 ~3 minecraft:oak_hanging_sign[rotation=8,attached=false]{front_text:{messages:['\"\"','\"Living\"','\"world\"','\"\"']}}",
			"setblock ~15 ~4 ~3 minecraft:spruce_planks",
			"fill ~13 ~3 ~8 ~13 ~3 ~8 minecraft:lantern");
	private static final List<String> FIRE = List.of(
			"setblock ~1 ~ ~6 minecraft:campfire",
			"setblock ~4 ~ ~6 minecraft:soul_campfire",
			"setblock ~-2 ~-1 ~6 minecraft:netherrack",
			"setblock ~-2 ~ ~6 minecraft:fire",
			"fill ~-1 ~-3 ~12 ~5 ~-1 ~18 minecraft:stone",
			"fill ~0 ~-2 ~13 ~4 ~-1 ~17 minecraft:lava",
			"fill ~2 ~ ~-1 ~2 ~1 ~-1 minecraft:oak_fence",
			"setblock ~2 ~2 ~-1 minecraft:lantern");
	private static final List<String> PORTAL = List.of(
			"fill ~-30 ~-1 ~-3 ~-27 ~3 ~-3 minecraft:obsidian",
			"fill ~-29 ~ ~-3 ~-28 ~2 ~-3 minecraft:nether_portal[axis=x]");
	/** Below everything else, with ores in its walls. */
	private static final List<String> CAVE = List.of(
			"fill ~-10 ~-30 ~-10 ~10 ~-18 ~10 minecraft:stone",
			"fill ~-7 ~-28 ~-7 ~7 ~-22 ~7 minecraft:air",
			"setblock ~8 ~-26 ~-2 minecraft:diamond_ore",
			"setblock ~8 ~-26 ~-1 minecraft:diamond_ore",
			"setblock ~8 ~-27 ~2 minecraft:gold_ore",
			"setblock ~8 ~-25 ~3 minecraft:redstone_ore",
			"setblock ~8 ~-27 ~5 minecraft:emerald_ore",
			"setblock ~8 ~-26 ~4 minecraft:iron_ore",
			"setblock ~5 ~-28 ~0 minecraft:torch",
			"setblock ~-5 ~-28 ~5 minecraft:torch");

	private Terrarium() {}

	static void build() {
		Show.step(2, () -> Garden.command("gamemode spectator @a"));
		Show.step(6, () -> look("~0 ~8 ~-2 0 20"));
		for (var part : List.of(GROUND, TREES, WATER, HOUSE, FIRE, PORTAL, CAVE)) {
			Show.step(1.5, () -> part.forEach(Garden::command));
		}
		// The water has to get down
		Show.step(6, () -> Garden.command("kill @e[type=!player]"));
	}

	/** @param where with the angles, like ~1 ~5 ~3 90 10 */
	static void look(String where) {
		Garden.command("tp @a " + where);
	}

	/** Each effect by itself, at its place and time. */
	static void prices() {
		if (!Effects.isPossible()) {
			throw new IllegalStateException("One effect has to be on when the game starts: SETTINGS=pollen=true");
		}
		var own = Settings.get();
		build();
		compare(own, "fallingLeaves", "~-8 ~3 ~-6 160 -10", "time set 6000", n -> own.fallingLeaves = n, 0, Living.USUAL);
		compare(own, "pollen", "~0 ~3 ~2 180 15", "time set 6000", on -> own.pollen = on);
		compare(own, "fireSparks", "~1 ~3 ~0 0 20", "time set 18000", on -> own.fireSparks = on);
		compare(own, "lavaBubbles", "~2 ~4 ~8 0 35", "time set 18000", on -> own.lavaBubbles = on);
		compare(own, "fireflies", "~0 ~3 ~2 180 15", "time set 18000", n -> own.fireflies = n, 0, Living.USUAL);
		compare(own, "moths", "~0 ~3 ~2 180 15", "time set 18000", on -> own.moths = on);
		compare(own, "driftingSand", "~36 ~3 ~10 180 15", "time set 6000", on -> own.driftingSand = on);
		compare(own, "waterfallMist", "~-14 ~3 ~6 0 5", "time set 6000", on -> own.waterfallMist = on);
		compare(own, "swayingLanterns", "~13 ~3 ~-2 0 -5", "time set 6000", on -> own.swayingLanterns = on);
		compare(own, "caveDust", "~-3 ~-25 ~0 -90 5", "time set 6000", on -> own.caveDust = on);
		compare(own, "oreGlints", "~-3 ~-25 ~0 -90 5", "time set 6000", on -> own.oreGlints = on);
		compare(own, "portalMotes", "~-28 ~1 ~2 180 5", "time set 18000", on -> own.portalMotes = on);
		Show.step(8, () -> Garden.command("weather rain"));
		compare(own, "gustyRain", "~10 ~4 ~-4 20 0", "time set 6000", on -> own.gustyRain = on);
		compare(own, "roofDrops", "~10 ~4 ~-4 20 0", "time set 6000", on -> own.roofDrops = on);
		compare(own, "fineSplashes", "~10 ~4 ~-4 20 0", "time set 6000", on -> own.fineSplashes = on);
		Show.step(4, () -> Garden.command("weather clear"));
		Show.step(1, () -> {
			look("~0 ~8 ~-2 0 20");
			Living.NONE.apply(own);
		});
		Prices.compareSlowly("living", all -> all.apply(own), Living.NONE, Living.SOME, Living.ALL);
	}

	private static void compare(Settings own, String name, String where, String time, Consumer<Boolean> set) {
		compare(own, name, where, time, set, false, true);
	}

	private static <T> void compare(Settings own, String name, String where, String time, Consumer<T> set, T off, T on) {
		Show.step(3, () -> {
			Living.NONE.apply(own);
			Garden.command(time);
			look(where);
		});
		Prices.compareSlowly(name, set, off, on);
		Show.step(0, () -> set.accept(off));
	}
}
