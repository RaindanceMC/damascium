package de.raindancer118.damascium.duel;

import java.util.ArrayList;
import java.util.List;

/** The scenes of the bench for 1.21.1 that compare without shader packs, in the commands of 26.4.1. */
final class Stage {
	private static final int HEIGHT = 220;
	private static final String[] ANIMALS = {"cow", "sheep", "pig", "chicken", "villager", "iron_golem", "horse", "wolf", "cat", "bee",
		"llama", "zombie_horse"};
	private static final String[] COLORS = {"white", "orange", "magenta", "light_blue", "yellow", "lime", "pink", "cyan"};

	/** What the shelves are changed to, see {@link #changes}. */
	private static final List<String> CHESTS = List.of("chest[facing=north]", "trapped_chest[facing=south]",
			"chest[facing=south,type=right]",
			"chest[facing=south,type=left]", "ender_chest[facing=south]");
	private static final List<String> SIGN_TEXTS = List.of("{front_text:{messages:['\"Other\"','\"words\"','\"\"','\"\"']}}",
			"{front_text:{color:\"red\"}}", "{front_text:{has_glowing_text:1b,color:\"lime\"}}",
			"{back_text:{messages:['\"Behind\"','\"\"','\"\"','\"\"']}}");
	private static final List<String> SHULKER_BOXES = List.of("black_shulker_box[facing=up]", "shulker_box[facing=up]",
			"red_shulker_box[facing=south]");

	private Stage() {}

	/** Commands for a scene of this name, empty for places that are just part of the world. */
	static List<String> commands(String name, int x, int z) {
		return switch (name) {
			case "mobs" -> mobs(x, z);
			case "storage" -> storage(x, z);
			case "farm" -> farm(x, z);
			default -> List.of();
		};
	}

	private static List<String> platform(int x, int z) {
		return new ArrayList<>(List.of(
				"forceload add " + (x - 32) + " " + (z - 32) + " " + (x + 31) + " " + (z + 31),
				"fill " + (x - 32) + " " + HEIGHT + " " + (z - 32) + " " + (x + 31) + " " + HEIGHT + " " + (z + 31) + " smooth_stone"));
	}

	/** Entities that stand still, so that only drawing them counts. */
	private static List<String> mobs(int x, int z) {
		var all = platform(x, z);
		for (int i = 0; i < 240; i++) {
			all.add("summon " + ANIMALS[i % ANIMALS.length] + at(x - 20 + i % 20 * 2, z - 24 + i / 20 * 2)
					+ "{NoAI:1b,Silent:1b,PersistenceRequired:1b,Rotation:[" + i * 37 % 360 + "f,0f]}");
		}
		for (int i = 0; i < 40; i++) {
			all.add("summon armor_stand" + at(x - 20 + i, z + 2)
					+ "{ShowArms:1b,NoGravity:1b,equipment:{feet:{id:\"diamond_boots\"},legs:{id:\"iron_leggings\"},"
					+ "chest:{id:\"diamond_chestplate\",components:{\"minecraft:enchantments\":{\"minecraft:protection\":4}}},head:{id:\"golden_helmet\"}}}");
			all.add("summon item" + at(x - 20 + i, z + 4) + "{NoGravity:1b,Age:-32768,PickupDelay:32767,Item:{id:\""
					+ (i % 2 == 0 ? "diamond_sword" : "oak_log") + "\",count:" + (1 + i) + "}}");
		}
		return all;
	}

	private static List<String> storage(int x, int z) {
		var all = platform(x, z);
		for (int i = 0; i < 320; i++) {
			int row = i / 32;
			var block = switch (row % 5) {
				case 0 -> "chest[facing=south]";
				case 1 ->
					"oak_sign[rotation=0]{front_text:{messages:[\"Shelf " + i + "\",\"iron, gold\",\"and redstone\",\"" + i * 64 + "\"]}}";
				case 2 -> COLORS[i % COLORS.length] + "_shulker_box[facing=up]";
				case 3 -> COLORS[i % COLORS.length]
						+ "_banner[rotation=0]{patterns:[{pattern:\"minecraft:creeper\",color:\"black\"},{pattern:\"minecraft:border\",color:\"red\"}]}";
				default -> "decorated_pot[facing=south]";
			};
			put(all, x - 16 + i % 32, z - 20 + row * 2, block);
		}
		return all;
	}

	/** Animals that think, hoppers that pass items around and redstone that never rests. */
	private static List<String> farm(int x, int z) {
		var all = platform(x, z);
		int low = HEIGHT + 1;
		fill(all, x - 31, low, z - 31, x + 30, low, z - 31, "oak_fence");
		fill(all, x - 31, low, z, x + 30, low, z, "oak_fence");
		fill(all, x - 31, low, z - 31, x - 31, low, z, "oak_fence");
		fill(all, x + 30, low, z - 31, x + 30, low, z, "oak_fence");
		for (int i = 0; i < 300; i++) {
			all.add("summon " + ANIMALS[i % 6] + at(x - 28 + i % 28 * 2, z - 28 + i / 28 * 2) + "{PersistenceRequired:1b}");
		}
		for (int row = 0; row < 8; row++) {
			int at = z + 4 + row * 2;
			fill(all, x - 28, low, at, x - 1, low, at, "hopper[facing=east]{Items:[{Slot:0b,id:\"minecraft:stone\",count:32}]}");
			put(all, x, at, "chest");
			for (int i = 0; i < 6; i++) {
				fill(all, x + 4 + i * 4, low, at, x + 6 + i * 4, low, at, "redstone_wire");
				put(all, x + 5 + i * 4, at, "observer[facing=up]");
				all.add("setblock " + (x + 5 + i * 4) + " " + (low + 1) + " " + at + " observer[facing=down]");
			}
		}
		return all;
	}

	private static void fill(List<String> all, int fromX, int fromY, int fromZ, int toX, int toY, int toZ, String block) {
		all.add("fill " + fromX + " " + fromY + " " + fromZ + " " + toX + " " + toY + " " + toZ + " " + block);
	}

	/** Sets a block on the platform. */
	private static void put(List<String> all, int x, int z, String block) {
		all.add("setblock" + at(x, z) + block);
	}

	/** Changes the data of a block on the platform. */
	private static void merge(List<String> all, int x, int z, String data) {
		all.add("data merge block" + at(x, z) + data);
	}

	/** On the platform. */
	private static String at(int x, int z) {
		return " " + x + " " + (HEIGHT + 1) + " " + z + " ";
	}
}
