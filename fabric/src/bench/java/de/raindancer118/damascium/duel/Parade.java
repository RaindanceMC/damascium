package de.raindancer118.damascium.duel;

import com.mojang.blaze3d.platform.NativeImage;
import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.models.PackModels;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;

/**
 * Mobs in rows, each row once with Minecraft's models and once with those of a resource pack, at the same tick:
 * RESOURCES=run/lab/packs/fresh-animations/FreshAnimations.zip LANE=look tools/duel.sh parade damascium -Dduel.show=true -Dduel.parade=true
 * Then some of them walk around, and at the end the switch has to bring back the very first picture.
 */
final class Parade {
	private static final String FIELD = "execute positioned 1300 230 1000 run ";
	private static final String GEAR = "ArmorItems:[{id:\"iron_boots\",count:1},{id:\"golden_leggings\",count:1},{id:\"diamond_chestplate\",count:1},{id:\"leather_helmet\",count:1}],HandItems:[{id:\"diamond_sword\",count:1},{id:\"shield\",count:1}]";
	private static final String SADDLE = "SaddleItem:{id:\"saddle\",count:1},Tame:1b";
	private static final List<List<String>> ROWS = List.of(
			List.of("cow", "mooshroom", "mooshroom{Type:\"brown\"", "pig{Saddle:1b", "sheep{Color:14b", "sheep{Sheared:1b", "chicken",
					"goat"),
			List.of("cow{Age:-9999", "pig{Age:-9999", "sheep{Age:-9999", "chicken{Age:-9999", "goat{Age:-9999", "wolf{Age:-9999",
					"horse{Age:-9999", "villager{Age:-9999"),
			List.of("horse{" + SADDLE + ",body_armor_item:{id:\"diamond_horse_armor\",count:1}", "donkey{ChestedHorse:1b," + SADDLE,
					"skeleton_horse", "llama{ChestedHorse:1b,body_armor_item:{id:\"red_carpet\",count:1}", "trader_llama",
					"camel{" + SADDLE, "strider{Saddle:1b"),
			List.of("wolf{Owner:[I;1,2,3,4],CollarColor:11b",
					"wolf{Owner:[I;1,2,3,4],Sitting:1b,body_armor_item:{id:\"wolf_armor\",count:1}", "cat{Owner:[I;1,2,3,4],CollarColor:4b",
					"ocelot", "fox{HandItems:[{id:\"sweet_berries\",count:1},{}]", "parrot", "bee", "rabbit"),
			List.of("zombie{" + GEAR, "husk", "drowned{HandItems:[{id:\"trident\",count:1},{}]", "zombie_villager",
					"skeleton{HandItems:[{id:\"bow\",count:1},{}]", "stray", "bogged", "wither_skeleton{" + GEAR),
			List.of("zombie{IsBaby:1b," + GEAR, "piglin{IsImmuneToZombification:1b," + GEAR, "piglin_brute{IsImmuneToZombification:1b",
					"zombified_piglin{HandItems:[{id:\"golden_sword\",count:1},{}]", "hoglin{IsImmuneToZombification:1b", "zoglin",
					"creeper", "creeper{powered:1b"),
			List.of("villager{VillagerData:{profession:\"librarian\",level:3,type:\"taiga\"}", "wandering_trader",
					"witch{HandItems:[{id:\"potion\",count:1},{}]", "evoker", "vindicator{HandItems:[{id:\"iron_axe\",count:1},{}]",
					"pillager{HandItems:[{id:\"crossbow\",count:1},{}]", "illusioner", "iron_golem"),
			List.of("spider", "cave_spider", "enderman{carriedBlockState:{Name:\"grass_block\"}", "slime{Size:2", "magma_cube{Size:2",
					"silverfish", "endermite", "snow_golem"),
			List.of("squid", "glow_squid", "guardian", "cod", "salmon", "pufferfish{PuffState:2", "dolphin", "turtle"),
			List.of("axolotl", "frog", "tadpole", "tropical_fish", "bat", "allay{HandItems:[{id:\"diamond\",count:1},{}]",
					"vex{HandItems:[{id:\"iron_sword\",count:1},{}]", "blaze"),
			List.of("panda", "polar_bear", "ravager", "sniffer", "shulker{Color:1b", "phantom", "breeze", "armadillo"));

	private static NativeImage first;

	private Parade() {}

	private static void command(String command) {
		Duel.command(FIELD + command);
	}

	private static void use(boolean models) {
		if (Settings.get().entityModels != models) {
			Settings.get().entityModels = models;
			PackModels.reload(Minecraft.getInstance());
		}
	}

	private static String summon(String mob, double x, double z, boolean moves) {
		int data = mob.indexOf('{');
		return "summon " + (data < 0 ? mob : mob.substring(0, data)) + " ~" + x + " ~1 ~" + z
				+ (data < 0 ? " {" : " " + mob.substring(data) + ",")
				+ (moves ? "" : "NoAI:1b,") + "Silent:1b,PersistenceRequired:1b,Rotation:[" + (moves ? 90 : 150) + "f,0f]}";
	}

	private static void clear() {
		command("kill @e[type=!player]");
		// What they drop
		Show.step(0.3, () -> command("kill @e[type=!player]"));
	}

	/** The smoke of the row before, which would hide the mobs and move between two pictures. */
	private static void blowAway() {
		var game = Minecraft.getInstance();
		game.particleEngine.setLevel(game.level);
	}

	private static void view(double y, double z, float pitch) {
		command("tp @a ~ ~" + y + " ~" + z + " 180 " + pitch);
	}

	static void plan(Minecraft game) {
		Show.step(2, () -> {
			game.options.hideGui = true;
			// They would move between two pictures
			game.options.cloudStatus().set(CloudStatus.OFF);
			command("tp @a ~ ~3 ~6 180 10");
			command("gamemode spectator @a");
			command("difficulty normal");
			command("time set 6000");
			for (var rule : List.of("doDaylightCycle", "doWeatherCycle", "doMobSpawning", "mobGriefing", "doMobLoot")) {
				command("gamerule " + rule + " false");
			}
			command("weather clear");
		});
		Show.step(2, () -> command("fill ~-14 ~ ~-14 ~14 ~ ~14 smooth_stone"));
		for (int row = 0; row < ROWS.size(); row++) {
			row(row, ROWS.get(row));
		}
		heads();
		walk();
		Show.step(0, () -> game.options.hideGui = false);
	}

	private static void row(int number, List<String> mobs) {
		Show.step(1.5, () -> {
			command("tick unfreeze");
			use(false);
			for (int i = 0; i < mobs.size(); i++) {
				command(summon(mobs.get(i), 2.2 * (i - (mobs.size() - 1) / 2.0), -3, false));
			}
			view(1.5, 5.5, 8);
		});
		Show.step(0.7, () -> command("tick freeze"));
		Show.step(0.1, Parade::blowAway);
		Show.step(0.1, () -> {
			Output.screenshot("row-%02d-minecraft".formatted(number));
			use(true);
		});
		Show.step(0.7, () -> Output.screenshot("row-%02d-pack".formatted(number)));
		// Some movements take their time
		Show.step(0.1, () -> Output.screenshot("row-%02d-pack-later".formatted(number)));
		Show.step(0.3, () -> command("execute as @e[type=!player] at @s run tp @s ~ ~ ~ 60 0"));
		Show.step(0.3, () -> command("tick step 20"));
		Show.step(1.2, Parade::blowAway);
		Show.step(0.1, () -> Output.screenshot("row-%02d-pack-side".formatted(number)));
		Show.step(0.5, Parade::clear);
	}

	private static void heads() {
		Show.step(1, () -> {
			command("tick unfreeze");
			var heads = List.of("skeleton_skull", "wither_skeleton_skull", "zombie_head", "creeper_head", "piglin_head", "dragon_head",
					"player_head");
			for (int i = 0; i < heads.size(); i++) {
				command("setblock ~" + (i - 3) + " ~1 ~2 " + heads.get(i) + "[rotation=8]");
			}
			command("setblock ~-4 ~1 ~2 red_shulker_box");
			view(1, 5.5, 12);
			use(false);
		});
		Show.step(0.5, () -> command("tick freeze"));
		Show.step(0.5, Parade::blowAway);
		Show.step(0.5, () -> {
			Output.screenshot("heads-minecraft");
			use(true);
		});
		Show.step(0.2, () -> Output.screenshot("heads-pack"));
		Show.step(0.5, () -> use(false));
		Show.step(0.5, () -> first = Screenshot.takeScreenshot(Minecraft.getInstance().getMainRenderTarget()));
		Show.step(0.5, () -> use(true));
		Show.step(0.5, () -> use(false));
		Show.step(0.5, () -> System.out.println("PARADE heads differ in " + different(first) + " pixels after switching on and off"));
		Show.step(0.5, () -> command("fill ~-4 ~1 ~2 ~4 ~1 ~2 air"));
	}

	private static int different(NativeImage before) {
		try (var now = Screenshot.takeScreenshot(Minecraft.getInstance().getMainRenderTarget()); before) {
			int count = 0;
			for (int y = 0; y < now.getHeight(); y++) {
				for (int x = 0; x < now.getWidth(); x++) {
					count += now.getPixelRGBA(x, y) != before.getPixelRGBA(x, y) ? 1 : 0;
				}
			}
			return count;
		}
	}

	private static void walk() {
		Show.step(1, () -> {
			command("tick unfreeze");
			use(true);
			command("fill ~-9 ~1 ~-9 ~9 ~2 ~3 glass hollow");
			command("fill ~-8 ~1 ~-8 ~8 ~2 ~2 air");
			var mobs = new ArrayList<String>();
			for (var mob : List.of("cow", "pig", "sheep", "chicken", "wolf", "cat", "fox", "horse{Tame:1b", "llama", "villager", "zombie",
					"iron_golem")) {
				mobs.add(mob);
			}
			for (int i = 0; i < mobs.size(); i++) {
				command(summon(mobs.get(i), i % 6 * 2.4 - 6, i / 6 * 4 - 6, true));
			}
			view(4, 7, 28);
		});
		for (int i = 0; i < 12; i++) {
			int number = i;
			Show.step(0.5, () -> Output.screenshot("walk-%02d".formatted(number)));
		}
		Show.step(0.5, Parade::clear);
	}
}
