package de.raindancer118.damascium.models;

import java.util.List;
import java.util.Map;
import java.util.function.BiPredicate;
import java.util.function.Function;
import net.minecraft.nbt.ByteTag;
import net.minecraft.nbt.CollectionTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Bee;
import net.minecraft.world.entity.animal.SnowGolem;

/**
 * Asks for something that an entity would save, like nbt.1.Items.0.id=minecraft:egg.
 *
 * @param path the names and places that lead there, * for all of them
 * @param shortcut gives the same without saving the entity, or null
 * @param value what is wanted, see {@link #matches}
 */
record NbtCondition(List<String> path, Function<Entity, Tag> shortcut, String value) implements BiPredicate<Entity, Memory> {
	/** What packs often ask for. Each one gives null if the entity has no such thing. */
	private static final Map<String, Function<Entity, Tag>> SHORTCUTS = Map.of("SleepingX", NbtCondition::sleepingX, "Pumpkin",
			NbtCondition::pumpkin, "HasNectar", NbtCondition::hasNectar);

	/** @param path with dots between the names */
	static NbtCondition of(String path, String value) {
		return new NbtCondition(List.of(path.split("\\.")), SHORTCUTS.get(path), value);
	}

	private static Tag sleepingX(Entity entity) {
		return entity instanceof LivingEntity living ? living.getSleepingPos().map(pos -> IntTag.valueOf(pos.getX())).orElse(null) : null;
	}

	private static Tag pumpkin(Entity entity) {
		return entity instanceof SnowGolem golem ? ByteTag.valueOf(golem.hasPumpkin()) : null;
	}

	private static Tag hasNectar(Entity entity) {
		return entity instanceof Bee bee ? ByteTag.valueOf(bee.hasNectar()) : null;
	}

	/** Writing down all an entity has takes a thousand times as long as every other condition. */
	boolean isSlow() {
		return shortcut == null;
	}

	@Override
	public boolean test(Entity entity, Memory memory) {
		if (shortcut != null) {
			return matches(shortcut.apply(entity), value);
		}
		var all = new CompoundTag();
		try {
			entity.saveWithoutId(all);
		} catch (RuntimeException unfinished) {
			// The player's own game does not know everything about an entity
		}
		var found = find(all, path);
		return found.isEmpty() ? matches(null, value) : found.stream().anyMatch(tag -> matches(tag, value));
	}

	private static List<Tag> find(Tag tag, List<String> path) {
		if (path.isEmpty()) {
			return List.of(tag);
		}
		var name = path.getFirst();
		var rest = path.subList(1, path.size());
		if (tag instanceof CompoundTag all) {
			if (name.equals("*")) {
				return all.getAllKeys().stream().flatMap(key -> find(all.get(key), rest).stream()).toList();
			}
			return all.contains(name) ? find(all.get(name), rest) : List.of();
		}
		if (tag instanceof CollectionTag<?> all) {
			if (name.equals("*")) {
				return all.stream().flatMap(one -> find(one, rest).stream()).toList();
			}
			boolean isThere = name.matches("\\d{1,6}") && Integer.parseInt(name) < all.size();
			return isThere ? find(all.get(Integer.parseInt(name)), rest) : List.of();
		}
		return List.of();
	}

	/**
	 * @param tag null if there is none
	 * @param value a text for {@link Patterns#text}, or exists:true, or raw: and how Minecraft would write the tag in a command
	 */
	static boolean matches(Tag tag, String value) {
		if (value.startsWith("!")) {
			return !matches(tag, value.substring(1));
		}
		if (value.startsWith("exists:")) {
			return tag != null == Boolean.parseBoolean(value.substring("exists:".length()));
		}
		if (tag == null) {
			return false;
		}
		if (value.startsWith("raw:")) {
			return Patterns.text(value.substring("raw:".length())).test(tag.toString());
		}
		return Patterns.text(value).test(tag instanceof NumericTag number ? number.getAsNumber().toString() : tag.getAsString());
	}
}
