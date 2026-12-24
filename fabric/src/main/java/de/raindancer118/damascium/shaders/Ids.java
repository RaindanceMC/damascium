// The format and the old numbers come from Iris (IdMap, BlockEntry, LegacyIdMap, LGPL-3.0, https://github.com/IrisShaders/Iris).
package de.raindancer118.damascium.shaders;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/** The numbers under which a pack knows blocks, items and entities. Names always have a namespace. */
public final class Ids {
	/**
	 * @param name of a block, or of a tag
	 * @param properties that a state must have, others do not matter
	 */
	public record Rule(int id, String name, boolean tag, Map<String, String> properties) {}

	private static final String BLOCK = "block.";
	private static final String LAYER = "layer.";
	/** A backslash in front of an empty line, where the preprocessor took something out. The value goes on behind it. */
	private static final Pattern CONTINUED = Pattern.compile("\\\\\\n\\s*\\n");
	/** Behind a line whose end was swallowed by a backslash too much. */
	private static final Pattern LOST_BREAK = Pattern.compile("(\\S) *block\\.");
	/** Of wool and glass, which had one number for all of them. */
	private static final String COLORS = "white orange magenta light_blue yellow lime pink gray light_gray cyan purple blue brown green red black";
	/** The number of Minecraft 1.12, then the blocks that have it now. */
	private static final String[] OLD_BLOCKS = {
		"1 stone granite diorite andesite", "2 grass_block", "4 cobblestone", "50 torch", "89 glowstone", "124 redstone_lamp", "12 sand",
		"24 sandstone", "41 gold_block", "42 iron_block", "57 diamond_block", "-123 emerald_block", "9 water", "11 lava", "79 ice",
		"18 oak_leaves birch_leaves jungle_leaves spruce_leaves acacia_leaves dark_oak_leaves", "31 grass seagrass sweet_berry_bush",
		"59 wheat carrots potatoes",
		"37 dandelion poppy blue_orchid allium azure_bluet red_tulip pink_tulip white_tulip orange_tulip oxeye_daisy cornflower lily_of_the_valley wither_rose",
		"175 sunflower lilac tall_grass large_fern rose_bush peony tall_seagrass", "51 fire", "111 lily_pad"};

	/** The first one that fits to a block state gives it its number, without any it has -1. */
	public final List<Rule> blocks = new ArrayList<>();
	public final Map<String, Integer> items = new HashMap<>();
	public final Map<String, Integer> entities = new HashMap<>();
	/** Blocks that are drawn as "solid", "cutout", "cutout_mipped" or "translucent", no matter what the game thinks. */
	public final Map<String, String> layers = new HashMap<>();

	/** The texts come out of the preprocessor and are null if the pack has no such file. */
	Ids(String blockText, String itemText, String entityText, Warnings warnings) {
		if (blockText == null) {
			addOldBlocks();
		} else {
			addBlocks(blockText, warnings);
		}
		add(items, itemText, "item.", warnings);
		add(entities, entityText, "entity.", warnings);
	}

	static String withNamespace(String name) {
		return name.indexOf(':') < 0 ? "minecraft:" + name : name;
	}

	/** Repairs the lines like Iris does before it reads them. */
	private static Map<String, String> pairs(String text) {
		return Pairs.read(LOST_BREAK.matcher(CONTINUED.matcher(text).replaceAll(" ")).replaceAll("$1\nblock."));
	}

	/** What stands behind the prefix, or null if it is no number. */
	private static Integer number(String key, String prefix, Warnings warnings) {
		try {
			return Integer.valueOf(key.substring(prefix.length()));
		} catch (NumberFormatException broken) {
			warnings.add("No number in " + key + " of " + prefix + "properties");
			return null;
		}
	}

	private static void add(Map<String, Integer> ids, String text, String prefix, Warnings warnings) {
		if (text == null) {
			return;
		}
		pairs(text).forEach((key, value) -> {
			Integer id = key.startsWith(prefix) ? number(key, prefix, warnings) : null;
			if (id == null) {
				return;
			}
			for (var name : value.split("\\s+")) {
				if (name.contains("=")) {
					warnings.add(prefix + "properties cannot look at properties like " + name);
				} else if (!name.isEmpty()) {
					ids.put(withNamespace(name), id);
				}
			}
		});
	}

	private void addBlocks(String text, Warnings warnings) {
		var tags = new ArrayList<Rule>();
		pairs(text).forEach((key, value) -> {
			if (key.startsWith(LAYER)) {
				addLayer(key.substring(LAYER.length()), value, warnings);
				return;
			}
			Integer id = key.startsWith(BLOCK) ? number(key, BLOCK, warnings) : null;
			if (id == null) {
				return;
			}
			for (var word : value.split("\\s+")) {
				if (!word.isEmpty()) {
					var rule = rule(id, word, warnings);
					(rule.tag ? tags : blocks).add(rule);
				}
			}
		});
		// A tag never wins against a name, no matter which of them stands first
		blocks.addAll(tags);
	}

	private void addLayer(String layer, String names, Warnings warnings) {
		if (!List.of("solid", "cutout", "cutout_mipped", "translucent").contains(layer)) {
			warnings.add("Unknown layer." + layer + " in block.properties");
			return;
		}
		for (var name : names.split("\\s+")) {
			if (!name.isEmpty() && !name.startsWith("%")) {
				layers.put(withNamespace(name), layer);
			}
		}
	}

	/** Something like "oak_door", "minecraft:lantern:hanging=false" or "%logs". */
	private static Rule rule(int id, String word, Warnings warnings) {
		boolean tag = word.startsWith("%");
		String[] parts = (tag ? word.substring(1) : word).split(":");
		boolean namespace = parts.length > 1 && !parts[1].contains("=");
		var properties = new LinkedHashMap<String, String>();
		for (int i = namespace ? 2 : 1; i < parts.length; i++) {
			int equals = parts[i].indexOf('=');
			if (equals < 1 || equals == parts[i].length() - 1) {
				warnings.add("Not a property in block." + id + ": " + word);
			} else {
				properties.put(parts[i].substring(0, equals), parts[i].substring(equals + 1));
			}
		}
		String name = parts.length == 0 ? "" : parts[0];
		return new Rule(id, namespace ? name + ":" + parts[1] : "minecraft:" + name, tag, Map.copyOf(properties));
	}

	/** Packs without a block.properties still count like Minecraft 1.12 did. */
	private void addOldBlocks() {
		for (var line : OLD_BLOCKS) {
			String[] words = line.split(" ");
			for (int i = 1; i < words.length; i++) {
				addOldBlock(Integer.parseInt(words[0]), words[i]);
			}
		}
		for (var color : COLORS.split(" ")) {
			addOldBlock(35, color + "_wool");
			addOldBlock(95, color + "_stained_glass");
			addOldBlock(160, color + "_stained_glass_pane");
		}
	}

	private void addOldBlock(int id, String name) {
		blocks.add(new Rule(id, "minecraft:" + name, false, Map.of()));
	}
}
