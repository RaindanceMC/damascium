package de.raindancer118.damascium.models;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.BiPredicate;
import java.util.function.DoublePredicate;
import java.util.function.Predicate;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Cat;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.animal.horse.Llama;
import net.minecraft.world.entity.monster.Phantom;
import net.minecraft.world.entity.monster.Shulker;
import net.minecraft.world.entity.monster.Slime;
import net.minecraft.world.entity.npc.VillagerDataHolder;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * What one of the {@link Rules} can ask for about an entity. Biome and height are those where the entity was met, so it does not turn into
 * another one when it walks away.
 */
final class Conditions {
	private static final int TICKS_PER_DAY = 24000;

	private interface Question {
		/** @return {@link Double#NaN} if the entity has no such number, which is in no range */
		double ask(Entity entity, Memory memory);
	}

	private Conditions() {}

	/**
	 * @param path of what is asked for, if the condition is about NBT
	 * @return null for what is no condition, or none that anybody has written down
	 */
	static BiPredicate<Entity, Memory> read(String name, String path, String value) {
		return switch (name) {
			case "blocks" -> {
				var blocks = words(value).map(Conditions::block).toList();
				// Paths and crops are where the feet are, everything else is below them
				yield (entity, memory) -> isAt(entity, entity.blockPosition(), blocks) || isAt(entity, entity.getOnPos(), blocks);
			}
			case "nbt" -> NbtCondition.of(path, value);
			case "biomes" -> {
				var biomes = words(value).map(biome -> ResourceLocation.parse(biome.toLowerCase(Locale.ROOT))).toList();
				yield (entity, memory) -> biomes.stream().anyMatch(entity.level().getBiome(memory.met)::is);
			}
			case "heights" -> number(Patterns.ranges(value), (entity, memory) -> memory.met.getY());
			case "minHeight" -> number(y -> y >= Integer.parseInt(value), (entity, memory) -> memory.met.getY());
			case "maxHeight" -> number(y -> y <= Integer.parseInt(value), (entity, memory) -> memory.met.getY());
			case "name" -> {
				var wanted = Patterns.text(value);
				yield (entity, memory) -> entity.hasCustomName() && wanted.test(entity.getCustomName().getString());
			}
			case "baby" -> (entity, memory) -> entity instanceof LivingEntity living && living.isBaby() == Boolean.parseBoolean(value);
			case "health" -> {
				boolean isShare = value.contains("%");
				yield number(Patterns.ranges(value.replace("%", "")), (entity, memory) -> health(entity, isShare));
			}
			case "moonPhase" -> number(Patterns.ranges(value), (entity, memory) -> entity.level().getMoonPhase());
			case "dayTime" -> number(Patterns.ranges(value), (entity, memory) -> entity.level().getDayTime() % TICKS_PER_DAY);
			case "sizes" -> number(Patterns.ranges(value), (entity, memory) -> size(entity));
			case "weather" -> {
				var weathers = words(value).toList();
				yield (entity, memory) -> weathers.contains(weather(entity.level()));
			}
			case "colors", "collarColors" -> {
				var colors = words(value).toList();
				yield (entity, memory) -> {
					var color = color(entity);
					return color != null && colors.contains(color.getName());
				};
			}
			case "professions" -> {
				var professions = words(value).map(Conditions::profession).toList();
				yield (entity, memory) -> entity instanceof VillagerDataHolder villager
						&& professions.stream().anyMatch(profession -> profession.test(villager));
			}
			default -> null;
		};
	}

	private static Stream<String> words(String text) {
		return Arrays.stream(text.split("\\s+"));
	}

	private static BiPredicate<Entity, Memory> number(DoublePredicate wanted, Question question) {
		return (entity, memory) -> wanted.test(question.ask(entity, memory));
	}

	private static double health(Entity entity, boolean isShare) {
		if (!(entity instanceof LivingEntity living)) {
			return Double.NaN;
		}
		return isShare ? 100 * living.getHealth() / living.getMaxHealth() : living.getHealth();
	}

	private static double size(Entity entity) {
		return switch (entity) {
			case Slime slime -> slime.getSize() - 1;
			case Phantom phantom -> phantom.getPhantomSize();
			default -> Double.NaN;
		};
	}

	private static String weather(Level level) {
		if (level.isThundering()) {
			return "thunder";
		}
		return level.isRaining() ? "rain" : "clear";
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

	/** @param text like farmer:1,3-4 with the levels, or minecraft:farmer */
	private static Predicate<VillagerDataHolder> profession(String text) {
		var words = text.split(":");
		boolean hasLevels = words[words.length - 1].matches("[\\d,-]+");
		var levels = hasLevels ? Patterns.ranges(words[words.length - 1].replace(',', ' ')) : null;
		var id = ResourceLocation.parse(hasLevels ? text.substring(0, text.lastIndexOf(':')) : text);
		return villager -> BuiltInRegistries.VILLAGER_PROFESSION.getKey(villager.getVillagerData().getProfession()).equals(id)
				&& (levels == null || levels.test(villager.getVillagerData().getLevel()));
	}

	private static boolean isAt(Entity entity, BlockPos pos, List<Predicate<BlockState>> blocks) {
		var state = entity.level().getBlockState(pos);
		return !state.isAir() && blocks.stream().anyMatch(block -> block.test(state));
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
}
