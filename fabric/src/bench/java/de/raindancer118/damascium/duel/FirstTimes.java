package de.raindancer118.damascium.duel;

import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.level.block.EntityBlock;

/**
 * Meets every mob, every block with something inside, every particle, every window and all dimensions once, with -Dduel.meet=true, and
 * tells how long that held up frames. Whatever is loaded meanwhile is what tools/classes.py puts into play.classes.
 */
final class FirstTimes {
	static final boolean IS_WANTED = Boolean.getBoolean("duel.meet");
	private static final String IN_FRONT = "execute as @p at @s rotated as @s positioned ^ ^ ^5 run ";
	/** Milliseconds, a frame that takes longer is noticed. */
	private static final double SLOW = 8;
	/** What a player does to the world and the world to a player. */
	private static final List<String> EVENTS = List.of(
			"weather thunder", "time set 18000", "title @a title \"first\"", "bossbar add duel:first \"first\"",
			"bossbar set duel:first players @a", "scoreboard objectives add first dummy", "scoreboard objectives setdisplay sidebar first",
			"scoreboard players set @p first 1", "advancement grant @a everything", "recipe give @a *", "xp add @a 5 levels",
			"give @p minecraft:diamond_sword", "give @p minecraft:filled_map", "give @p minecraft:shield", "give @p minecraft:potion",
			"effect give @p minecraft:speed 5", "effect give @p minecraft:darkness 3", "damage @p 1", IN_FRONT + "summon minecraft:tnt",
			"tellraw @a \"first\"", "worldborder warning distance 10", "weather rain", "time set 6000");

	private static int slowFrames;
	private static double longest;
	private static double lost;
	private static String now;
	/** What happened last before the longest one. */
	private static String culprit;

	private FirstTimes() {}

	static void frame(double ms) {
		if (ms > SLOW) {
			slowFrames++;
			culprit = ms > longest ? now : culprit;
			longest = Math.max(longest, ms);
			lost += ms - SLOW;
		}
	}

	private static void report(String what) {
		if (what != null) {
			System.out.println("DUEL first %-10s %3d frames over %.0f ms, %.0f ms too long together, longest %.1f ms after %s".formatted(
					what, slowFrames, SLOW, lost, longest, culprit));
		}
		slowFrames = 0;
		longest = lost = 0;
	}

	/** @param step takes the seconds after it as well */
	static void plan(Minecraft game, BiConsumer<Double, Runnable> step, Consumer<String> server, Consumer<Screen> show) {
		Consumer<String> command = line -> {
			now = line;
			server.accept(line);
		};
		Consumer<String> soon = line -> step.accept(0.25, () -> command.accept(line));
		Consumer<String> report = what -> step.accept(0.0, () -> report(what));
		// Nobody meets anything in the first seconds
		step.accept(10.0, () -> command.accept("gamemode creative @a"));
		report.accept(null);
		for (var kind : BuiltInRegistries.ENTITY_TYPE.keySet()) {
			soon.accept(IN_FRONT + "summon " + kind);
			soon.accept("kill @e[type=!player]");
		}
		report.accept("mobs");
		BuiltInRegistries.BLOCK.stream().filter(EntityBlock.class::isInstance).map(BuiltInRegistries.BLOCK::getKey)
				.forEach(block -> soon.accept(IN_FRONT + "setblock ~ ~ ~ " + block + " destroy"));
		report.accept("blocks");
		BuiltInRegistries.PARTICLE_TYPE.stream().filter(SimpleParticleType.class::isInstance).map(BuiltInRegistries.PARTICLE_TYPE::getKey)
				.forEach(particle -> soon.accept(IN_FRONT + "particle " + particle));
		report.accept("particles");
		EVENTS.forEach(line -> step.accept(1.0, () -> command.accept(line)));
		report.accept("events");
		for (var mode : List.of("creative", "survival")) {
			step.accept(0.5, () -> command.accept("gamemode " + mode + " @a"));
			step.accept(0.5, () -> {
				now = "the inventory";
				show.accept(new InventoryScreen(game.player));
			});
			step.accept(0.3, () -> game.player.closeContainer());
		}
		for (var menu : BuiltInRegistries.MENU) {
			step.accept(0.3, () -> open(game, menu));
			step.accept(0.1, () -> game.player.closeContainer());
		}
		step.accept(0.5, () -> {
			now = "the pause";
			show.accept(new PauseScreen(true));
		});
		step.accept(0.2, () -> show.accept(null));
		report.accept("windows");
		soon.accept("gamemode spectator @a");
		for (var dimension : List.of("the_nether", "the_end", "overworld")) {
			step.accept(8.0, () -> command.accept("execute in minecraft:" + dimension + " run tp @a 20 100 20"));
		}
		report.accept("dimensions");
	}

	/** Without a block behind it on the server, which nobody notices as long as nothing is clicked. */
	private static void open(Minecraft game, MenuType<?> menu) {
		now = BuiltInRegistries.MENU.getKey(menu).toString();
		try {
			MenuScreens.create(menu, game, 1, Component.literal("first"));
		} catch (RuntimeException needsMore) {
			System.out.println("DUEL no window for " + now + ": " + needsMore);
		}
	}
}
