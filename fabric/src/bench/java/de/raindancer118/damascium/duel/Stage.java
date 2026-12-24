package de.raindancer118.damascium.duel;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

/**
 * Scenes nature does not provide, built from commands on a platform in the air: same place and same things for every fighter. A server
 * without a screen builds them too, so nothing of the client may be in here.
 */
final class Stage {
	static final int HEIGHT = 220;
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
			case "glow" -> glow(x, z);
			case "players" -> platform(x, z);
			case "storage" -> storage(x, z);
			case "shelves" -> shelves(x, z);
			case "farm" -> farm(x, z);
			case "gallery" -> gallery(x, z);
			case "storm" -> storm(x, z);
			// Deep enough that the map of a pack's light ends before the grass above
			case "cave" -> List.of("fill " + (x - 9) + " -52 " + (z - 9) + " " + (x + 9) + " -44 " + (z + 25) + " air");
			case "nether" ->
				List.of("execute in the_nether run fill " + (x - 12) + " 60 " + (z - 8) + " " + (x + 12) + " 74 " + (z + 16) + " air");
			default -> List.of();
		};
	}

	/** The dimension that a scene is in. */
	static String world(String name) {
		return switch (name) {
			case "nether" -> "the_nether";
			case "end" -> "the_end";
			default -> "overworld";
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
					+ "{ShowArms:1b,NoGravity:1b,ArmorItems:[{id:\"diamond_boots\",count:1},{id:\"iron_leggings\",count:1},"
					+ "{id:\"diamond_chestplate\",count:1,components:{\"minecraft:enchantments\":{levels:{\"minecraft:protection\":4}}}},{id:\"golden_helmet\",count:1}]}");
			all.add("summon item" + at(x - 20 + i, z + 4) + "{NoGravity:1b,Age:-32768,PickupDelay:32767,Item:{id:\""
					+ (i % 2 == 0 ? "diamond_sword" : "oak_log") + "\",count:" + (1 + i) + "}}");
		}
		return all;
	}

	/** Things with an outline, one of them behind a wall. */
	private static List<String> glow(int x, int z) {
		var all = platform(x, z);
		fill(all, x - 2, HEIGHT + 1, z - 2, x + 2, HEIGHT + 4, z - 2, "stone");
		for (int i = 0; i < 12; i++) {
			all.add("summon " + ANIMALS[i] + at(x - 11 + 2 * i, z - 6) + "{NoAI:1b,Silent:1b,Glowing:1b,PersistenceRequired:1b}");
		}
		return all;
	}

	private static List<String> storage(int x, int z) {
		var all = platform(x, z);
		for (int i = 0; i < 320; i++) {
			int row = i / 32;
			var block = switch (row % 5) {
				case 0 -> "chest[facing=south]";
				case 1 -> "oak_sign[rotation=0]{front_text:{messages:['\"Shelf " + i + "\"','\"iron, gold\"','\"and redstone\"','\""
						+ i * 64 + "\"']}}";
				case 2 -> COLORS[i % COLORS.length] + "_shulker_box[facing=up]";
				case 3 -> COLORS[i % COLORS.length]
						+ "_banner[rotation=0]{patterns:[{pattern:\"minecraft:creeper\",color:\"black\"},{pattern:\"minecraft:border\",color:\"red\"}]}";
				default -> "decorated_pot[facing=south]";
			};
			put(all, x - 16 + i % 32, z - 20 + row * 2, block);
		}
		return all;
	}

	/** Everything that is drawn like a mob but hardly ever changes. */
	private static List<String> shelves(int x, int z) {
		var all = storage(x, z);
		int above = HEIGHT + 2;
		fill(all, x - 16, above, z + 4, x + 15, above, z + 4, "glass");
		for (int i = 0; i < 32; i++) {
			int at = x - 16 + i;
			bed(all, at, z, COLORS[i % COLORS.length]);
			put(all, at, z + 2, (i % 2 == 0 ? "skeleton_skull" : "piglin_head") + "[rotation=" + i % 16 + "]");
			put(all, at, z + 4, "oak_hanging_sign[rotation=0]{front_text:{messages:['\"" + i + "\"','\"hangs\"','\"here\"','\"\"']}}");
			put(all, at, z + 6, "chest[facing=south,type=" + (i % 2 == 0 ? "right" : "left") + "]");
		}
		return all;
	}

	private static void bed(List<String> all, int x, int z, String color) {
		put(all, x, z, color + "_bed[facing=north,part=foot]");
		put(all, x, z - 1, color + "_bed[facing=north,part=head]");
	}

	/** One of everything that shader packs have a program or a number for. */
	private static List<String> gallery(int x, int z) {
		var all = platform(x, z);
		all.add("difficulty normal");
		fill(all, x - 18, HEIGHT - 2, z - 6, x - 7, HEIGHT - 1, z + 5, "sand");
		fill(all, x - 17, HEIGHT - 1, z - 5, x - 8, HEIGHT, z + 4, "water");
		fill(all, x - 1, HEIGHT, z - 13, x + 1, HEIGHT, z - 11, "iron_block");
		fill(all, x + 14, HEIGHT, z - 13, x + 16, HEIGHT, z - 11, "end_portal");
		var blocks = List.of("red_stained_glass", "ice", "slime_block", "honey_block", "glowstone", "sea_lantern", "torch", "soul_lantern",
				"redstone_block", "lava_cauldron", "campfire", "enchanting_table", "lectern", "bell", "conduit", "chest", "cobweb",
				"nether_portal", "fire", "oak_fence");
		for (int i = 0; i < blocks.size(); i++) {
			put(all, x - 5 + i, z - 8, blocks.get(i));
		}
		put(all, x, z - 12, "beacon");
		put(all, x + 6, z - 14, "end_gateway");
		var things = List.of("enderman", "spider", "creeper{powered:1b", "slime{Size:2", "glow_squid", "allay", "breeze", "vex", "phantom",
				"warden", "cow{CustomName:'\"A cow\"',CustomNameVisible:1b", "wither_skeleton", "blaze", "tnt{fuse:32000", "minecart",
				"end_crystal", "text_display{text:'\"Text in the air\"'", "block_display{block_state:{Name:\"oak_leaves\"}",
				"item_display{item:{id:\"diamond_sword\",count:1,components:{\"minecraft:enchantment_glint_override\":true}}",
				"armor_stand{ArmorItems:[{id:\"leather_boots\",count:1},{id:\"iron_leggings\",count:1,components:{\"minecraft:trim\":{pattern:\"minecraft:coast\","
						+ "material:\"minecraft:gold\"}}},{id:\"elytra\",count:1},{id:\"diamond_helmet\",count:1,components:{\"minecraft:enchantment_glint_override\":true}}]");
		for (int i = 0; i < things.size(); i++) {
			var thing = things.get(i);
			int data = thing.indexOf('{');
			all.add("summon " + (data < 0 ? thing : thing.substring(0, data)) + at(x - 5 + i % 10 * 2, z - 4 + i / 10 * 4)
					+ (data < 0 ? "{" : thing.substring(data) + ",")
					+ "NoAI:1b,Silent:1b,NoGravity:1b,PersistenceRequired:1b,Rotation:[20f,0f]}");
		}
		all.add("summon boat" + at(x - 12, z) + "{NoGravity:1b}");
		all.add("summon horse" + at(x + 15, z - 5)
				+ "{body_armor_item:{id:\"diamond_horse_armor\",count:1},NoAI:1b,Silent:1b,PersistenceRequired:1b,Rotation:[90f,0f]}");
		all.add("item replace entity @a weapon.mainhand with diamond_sword[enchantment_glint_override=true]");
		all.add("item replace entity @a weapon.offhand with red_stained_glass");
		all.add("gamemode creative @a");
		return all;
	}

	private static List<String> storm(int x, int z) {
		var all = gallery(x, z);
		all.add("weather rain");
		return all;
	}

	/** Changes about half of what stands there: each kind in every way that it can look different. Empty for most scenes. */
	static List<String> changes(String name, int x, int z) {
		if (!name.equals("shelves")) {
			return List.of();
		}
		var all = new ArrayList<String>();
		for (int i = 0; i < 320; i++) {
			change(all, i / 32 % 5, i % 8, x - 16 + i % 32, z - 20 + i / 32 * 2);
		}
		for (int i = 0; i < 32; i += 3) {
			int at = x - 16 + i;
			bed(all, at, z, "black");
			put(all, at, z + 2, (i % 2 == 0 ? "skeleton_skull[rotation=" + (i + 5) % 16 : "dragon_head[rotation=" + i % 16) + "]");
			merge(all, at, z + 4, "{front_text:{messages:['\"changed\"','\"\"','\"\"','\"\"']}}");
		}
		// Darker on one side, brighter on the other
		fill(all, x + 4, HEIGHT + 20, z - 30, x + 31, HEIGHT + 20, z + 12, "smooth_stone");
		fill(all, x - 14, HEIGHT + 3, z - 20, x - 8, HEIGHT + 3, z + 8, "light[level=12]");
		return all;
	}

	/** @param way more than there are ways to change this kind leave it as it is */
	private static void change(List<String> all, int kind, int way, int x, int z) {
		switch (kind) {
			case 0 -> {
				if (way < CHESTS.size()) {
					put(all, x, z, CHESTS.get(way));
				}
			}
			case 1 -> {
				if (way == 0) {
					put(all, x, z, "birch_sign[rotation=4]{front_text:{messages:['\"New\"','\"wood\"','\"\"','\"\"']}}");
				} else if (way <= SIGN_TEXTS.size()) {
					merge(all, x, z, SIGN_TEXTS.get(way - 1));
				}
			}
			case 2 -> {
				if (way < SHULKER_BOXES.size()) {
					put(all, x, z, SHULKER_BOXES.get(way));
				}
			}
			case 4 -> {
				if (way == 0) {
					put(all, x, z, "decorated_pot[facing=east]");
				} else if (way == 1) {
					merge(all, x, z, "{sherds:[\"minecraft:angler_pottery_sherd\",\"minecraft:brick\","
							+ "\"minecraft:heart_pottery_sherd\",\"minecraft:skull_pottery_sherd\"]}");
				}
			}
			default -> {
			}
		}
	}

	/** Lifts every fourth lid of the double chests. */
	static void open(ServerLevel level, int x, int z) {
		for (int i = 0; i < 32; i += 8) {
			for (int half = 0; half < 2; half++) {
				var pos = new BlockPos(x - 16 + i + half, HEIGHT + 1, z + 6);
				level.blockEvent(pos, level.getBlockState(pos).getBlock(), 1, 1);
			}
		}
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
