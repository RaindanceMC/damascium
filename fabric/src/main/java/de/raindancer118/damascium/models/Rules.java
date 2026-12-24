package de.raindancer118.damascium.models;

import java.io.IOException;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.function.BiPredicate;
import java.util.function.DoublePredicate;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.ByteTag;
import net.minecraft.nbt.CollectionTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Bee;
import net.minecraft.world.entity.animal.Cat;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.animal.SnowGolem;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.animal.horse.Llama;
import net.minecraft.world.entity.monster.Phantom;
import net.minecraft.world.entity.monster.Shulker;
import net.minecraft.world.entity.monster.Slime;
import net.minecraft.world.entity.npc.VillagerDataHolder;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.state.BlockState;

/** Which of several models an entity gets, from a .properties file next to them. */
final class Rules {
	/** How long it takes until an entity gets asked again, in ticks */
	private static final int SOON = 1;
	/** Writing down all an entity has takes a thousand times as long as everything else here. */
	private static final int LATER = 20;
	/** What is known without writing everything down */
	private static final Map<String, Function<Entity, Tag>> KNOWN = Map.of(
			"SleepingX",
			entity -> entity instanceof LivingEntity living ? living.getSleepingPos().map(pos -> IntTag.valueOf(pos.getX())).orElse(null)
					: null,
			"Pumpkin", entity -> entity instanceof SnowGolem golem ? ByteTag.valueOf(golem.hasPumpkin()) : null, "HasNectar",
			entity -> entity instanceof Bee bee ? ByteTag.valueOf(bee.hasNectar()) : null);

	/** @param weights added up, one for each model */
	private record Rule(int number, List<BiPredicate<Entity, Memory>> conditions, int[] models, int[] weights, int seedOffset,
			boolean isLikeVehicle) {}

	private final List<Rule> rules = new ArrayList<>();
	private int wait = SOON;

	private Rules() {}

	/** All models with the same chance, if there is no file. */
	static Rules any(int[] models) {
		var rules = new Rules();
		rules.rules.add(new Rule(0, List.of(), models, null, 0, false));
		rules.wait = Integer.MAX_VALUE;
		return rules;
	}

	static Rules read(String text) {
		var properties = new Properties();
		try {
			properties.load(new StringReader(text));
		} catch (IOException | IllegalArgumentException nonsense) {
			throw new Broken(nonsense.getMessage());
		}
		var rules = new Rules();
		var numbers = new HashSet<Integer>();
		for (var name : properties.stringPropertyNames()) {
			var words = name.split("\\.");
			if (words.length > 1 && words[1].matches("\\d{1,6}")) {
				numbers.add(Integer.parseInt(words[1]));
			}
		}
		try {
			numbers.stream().sorted().map(number -> rules.rule(properties, number)).filter(rule -> rule != null).forEach(rules.rules::add);
		} catch (NumberFormatException | PatternSyntaxException nonsense) {
			throw new Broken(nonsense.getMessage());
		}
		return rules;
	}

	private Rule rule(Properties properties, int number) {
		var models = value(properties, number, "models", "textures", "skins");
		if (models == null) {
			return null;
		}
		var conditions = new ArrayList<BiPredicate<Entity, Memory>>();
		for (var name : properties.stringPropertyNames()) {
			var words = name.split("\\.", 3);
			if (words.length > 1 && words[1].equals(Integer.toString(number))) {
				var condition = condition(words[0], words.length > 2 ? words[2] : "", properties.getProperty(name).strip());
				if (condition != null) {
					conditions.add(condition);
				}
			}
		}
		int[] weights = null;
		var given = value(properties, number, "weights");
		if (given != null) {
			weights = numbers(given);
			Arrays.parallelPrefix(weights, Integer::sum);
		}
		var offset = value(properties, number, "seedOffset");
		return new Rule(number, conditions, numbers(models), weights, offset == null ? 0 : Integer.parseInt(offset),
				"vehicle".equals(value(properties, number, "seedSource")));
	}

	private static String value(Properties properties, int number, String... names) {
		return Arrays.stream(names).map(name -> properties.getProperty(name + "." + number)).filter(value -> value != null).findFirst()
				.map(String::strip).orElse(null);
	}

	/** Finds out which model and which rule an entity has. Both are noted in what it remembers. */
	void choose(Entity entity, Memory memory) {
		// An entity that comes back into view starts to count again
		if (memory.model != 0 && entity.tickCount < memory.next && entity.tickCount + (long) wait >= memory.next) {
			return;
		}
		memory.next = wait == Integer.MAX_VALUE ? wait : entity.tickCount + wait;
		for (var rule : rules) {
			if (rule.conditions.stream().allMatch(condition -> condition.test(entity, memory))) {
				memory.rule = rule.number;
				memory.model = pick(rule, entity);
				return;
			}
		}
		memory.rule = 0;
		memory.model = 1;
	}

	private static int pick(Rule rule, Entity entity) {
		if (rule.models.length == 1) {
			return rule.models[0];
		}
		var source = rule.isLikeVehicle && entity.getVehicle() != null ? entity.getVehicle() : entity;
		double chance = Functions.random(source.getUUID().getLeastSignificantBits() + (double) rule.seedOffset);
		if (rule.weights == null || rule.weights.length != rule.models.length) {
			return rule.models[(int) (chance * rule.models.length)];
		}
		double at = chance * rule.weights[rule.weights.length - 1];
		int i = 0;
		while (i < rule.weights.length - 1 && at >= rule.weights[i]) {
			i++;
		}
		return rule.models[i];
	}

	/** @return null for what is no condition, or none that anybody has written down */
	private BiPredicate<Entity, Memory> condition(String name, String tag, String value) {
		return switch (name) {
			case "blocks" -> {
				var blocks = Arrays.stream(value.split("\\s+")).map(Rules::block).toList();
				// Paths and crops are where the feet are, everything else is below them
				yield (entity, memory) -> isAt(entity, entity.blockPosition(), blocks) || isAt(entity, entity.getOnPos(), blocks);
			}
			case "nbt" -> nbt(tag, value);
			case "biomes" -> {
				var biomes = Arrays.stream(value.split("\\s+")).map(biome -> ResourceLocation.parse(biome.toLowerCase(Locale.ROOT)))
						.toList();
				yield (entity, memory) -> biomes.stream().anyMatch(entity.level().getBiome(memory.met)::is);
			}
			case "heights" -> number(ranges(value), (entity, memory) -> memory.met.getY());
			case "minHeight" -> number(y -> y >= Integer.parseInt(value), (entity, memory) -> memory.met.getY());
			case "maxHeight" -> number(y -> y <= Integer.parseInt(value), (entity, memory) -> memory.met.getY());
			case "name" -> {
				var wanted = text(value);
				yield (entity, memory) -> entity.hasCustomName() && wanted.test(entity.getCustomName().getString());
			}
			case "baby" -> (entity, memory) -> entity instanceof LivingEntity living && living.isBaby() == Boolean.parseBoolean(value);
			case "health" -> {
				boolean isShare = value.contains("%");
				yield number(ranges(value.replace("%", "")), (entity, memory) -> !(entity instanceof LivingEntity living) ? Double.NaN
						: isShare ? 100 * living.getHealth() / living.getMaxHealth() : living.getHealth());
			}
			case "moonPhase" -> number(ranges(value), (entity, memory) -> entity.level().getMoonPhase());
			case "dayTime" -> number(ranges(value), (entity, memory) -> entity.level().getDayTime() % 24000);
			case "sizes" -> number(ranges(value), (entity, memory) -> entity instanceof Slime slime ? slime.getSize() - 1
					: entity instanceof Phantom phantom ? phantom.getPhantomSize() : Double.NaN);
			case "weather" -> {
				var weathers = List.of(value.split("\\s+"));
				yield (entity, memory) -> weathers
						.contains(entity.level().isThundering() ? "thunder" : entity.level().isRaining() ? "rain" : "clear");
			}
			case "colors", "collarColors" -> {
				var colors = List.of(value.split("\\s+"));
				yield (entity, memory) -> {
					var color = color(entity);
					return color != null && colors.contains(color.getName());
				};
			}
			case "professions" -> {
				var professions = Arrays.stream(value.split("\\s+")).map(Rules::profession).toList();
				yield (entity, memory) -> entity instanceof VillagerDataHolder villager
						&& professions.stream().anyMatch(profession -> profession.test(villager));
			}
			default -> null;
		};
	}

	private interface Asking {
		double ask(Entity entity, Memory memory);
	}

	private static BiPredicate<Entity, Memory> number(DoublePredicate wanted, Asking asking) {
		return (entity, memory) -> wanted.test(asking.ask(entity, memory));
	}

	private static boolean isAt(Entity entity, BlockPos pos, List<Predicate<BlockState>> blocks) {
		var state = entity.level().getBlockState(pos);
		return !state.isAir() && blocks.stream().anyMatch(block -> block.test(state));
	}

	private static DyeColor color(Entity entity) {
		return switch (entity) {
			case Wolf wolf -> wolf.getCollarColor();
			case Cat cat -> cat.getCollarColor();
			case Sheep sheep -> sheep.getColor();
			case Llama llama -> llama.getSwag();
			case Shulker shulker -> shulker.getColor();
			default -> null;
		};
	}

	private static Predicate<VillagerDataHolder> profession(String text) {
		var words = text.split(":");
		// The name may have the mod before it, and the levels behind it
		boolean hasLevels = words[words.length - 1].matches("[\\d,-]+");
		var levels = hasLevels ? ranges(words[words.length - 1].replace(',', ' ')) : null;
		var id = ResourceLocation.parse(hasLevels ? text.substring(0, text.lastIndexOf(':')) : text);
		return villager -> BuiltInRegistries.VILLAGER_PROFESSION.getKey(villager.getVillagerData().getProfession()).equals(id)
				&& (levels == null || levels.test(villager.getVillagerData().getLevel()));
	}

	/** @param text like oak_stairs:facing=east,west:half=bottom */
	private static Predicate<BlockState> block(String text) {
		var words = new ArrayList<>(List.of(text.split(":")));
		var name = words.removeFirst();
		if (!words.isEmpty() && !words.getFirst().contains("=")) {
			name += ":" + words.removeFirst();
		}
		// One that this version does not have yet, or no more, is never there
		var block = BuiltInRegistries.BLOCK.getOptional(ResourceLocation.tryParse(name)).orElse(null);
		var properties = words.stream().map(word -> word.split("=", 2)).toList();
		return state -> block != null && state.is(block)
				&& properties.stream().allMatch(property -> has(state, property[0], List.of(property[1].split(","))));
	}

	private static boolean has(BlockState state, String name, List<String> values) {
		return state.getValues().entrySet().stream().anyMatch(
				entry -> entry.getKey().getName().equals(name) && values.contains(entry.getValue().toString().toLowerCase(Locale.ROOT)));
	}

	private BiPredicate<Entity, Memory> nbt(String path, String value) {
		var known = KNOWN.get(path);
		if (known == null) {
			wait = LATER;
		}
		var words = List.of(path.split("\\."));
		return (entity, memory) -> {
			if (known != null) {
				return matches(known.apply(entity), value);
			}
			var all = new CompoundTag();
			try {
				entity.saveWithoutId(all);
			} catch (RuntimeException unfinished) {
				// The player's own game does not know everything about an entity
			}
			return find(all, words).stream().anyMatch(tag -> matches(tag, value)) || find(all, words).isEmpty() && matches(null, value);
		};
	}

	private static List<Tag> find(Tag tag, List<String> path) {
		if (path.isEmpty()) {
			return List.of(tag);
		}
		var rest = path.subList(1, path.size());
		if (tag instanceof CompoundTag all) {
			return path.getFirst().equals("*") ? all.getAllKeys().stream().flatMap(key -> find(all.get(key), rest).stream()).toList()
					: all.contains(path.getFirst()) ? find(all.get(path.getFirst()), rest) : List.of();
		}
		if (tag instanceof CollectionTag<?> all) {
			return path.getFirst().equals("*") ? all.stream().flatMap(one -> find(one, rest).stream()).toList()
					: path.getFirst().matches("\\d{1,6}") && Integer.parseInt(path.getFirst()) < all.size()
							? find(all.get(Integer.parseInt(path.getFirst())), rest)
							: List.of();
		}
		return List.of();
	}

	/** @param tag null if there is none */
	static boolean matches(Tag tag, String value) {
		if (value.startsWith("!")) {
			return !matches(tag, value.substring(1));
		}
		if (value.startsWith("exists:")) {
			return tag != null == Boolean.parseBoolean(value.substring(7));
		}
		if (tag == null) {
			return false;
		}
		return value.startsWith("raw:") ? text(value.substring(4)).test(tag.toString())
				: text(value).test(tag instanceof NumericTag number ? number.getAsNumber().toString() : tag.getAsString());
	}

	/** @param wanted a text, or how to recognize it */
	static Predicate<String> text(String wanted) {
		if (wanted.startsWith("!")) {
			return text(wanted.substring(1)).negate();
		}
		int colon = wanted.indexOf(':');
		var rest = wanted.substring(colon + 1);
		return switch (colon < 0 ? "" : wanted.substring(0, colon)) {
			case "pattern" -> wildcards(rest, 0);
			case "ipattern" -> wildcards(rest, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
			case "regex" -> Pattern.compile(rest).asMatchPredicate();
			case "iregex" -> Pattern.compile(rest, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE).asMatchPredicate();
			default -> wanted::equals;
		};
	}

	private static Predicate<String> wildcards(String text, int flags) {
		return Pattern.compile("\\Q" + text.replace("*", "\\E.*\\Q").replace("?", "\\E.\\Q") + "\\E", flags | Pattern.DOTALL)
				.asMatchPredicate();
	}

	/** @param text like 1-3 6 (-10)-15 */
	static DoublePredicate ranges(String text) {
		var number = "\\(?(-?\\d+)\\)?";
		var range = Pattern.compile(number + "(?:-" + number + ")?");
		var all = new ArrayList<int[]>();
		for (var word : text.strip().split("[\\s,]+")) {
			var found = range.matcher(word);
			if (!found.matches()) {
				throw new Broken("There is no range like " + word);
			}
			int from = Integer.parseInt(found.group(1));
			all.add(new int[] {from, found.group(2) == null ? from : Integer.parseInt(found.group(2))});
		}
		return value -> all.stream().anyMatch(one -> value >= one[0] && value <= one[1]);
	}

	private static int[] numbers(String text) {
		var all = new ArrayList<Integer>();
		for (var word : text.split("[\\s,]+")) {
			var ends = word.split("-");
			int from = Integer.parseInt(ends[0]);
			for (int i = from; i <= Integer.parseInt(ends[ends.length - 1]) && all.size() < 10000; i++) {
				all.add(i);
			}
		}
		return all.stream().mapToInt(i -> i).toArray();
	}
}
