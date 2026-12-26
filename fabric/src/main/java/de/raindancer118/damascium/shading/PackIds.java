package de.raindancer118.damascium.shading;

import de.raindancer118.damascium.shaders.Ids;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.ZombieVillager;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;

/** The numbers that a pack gives to blocks, items and entities, looked up once per kind. */
public final class PackIds {
	/** How often blocks got other tags. */
	private static final AtomicInteger TAG_CHANGES = new AtomicInteger();
	private static final int UNKNOWN = -1;

	/** Workers ask as well while this is replaced, but then everything they build is built again. */
	private volatile Map<BlockState, Integer> blocks;
	private final Map<Item, Integer> items = new HashMap<>();
	private final Map<EntityType<?>, Integer> entities = new HashMap<>();
	/** The names of the layers that the pack wants for blocks. */
	private final Map<Block, String> layers = new HashMap<>();
	private final Ids ids;
	/** Of {@link #TAG_CHANGES} when {@link #blocks} were looked up. */
	private int seenChanges = TAG_CHANGES.get();

	PackIds(Ids ids) {
		this.ids = ids;
		blocks = numbers(ids);
		ids.layers.forEach((name, layer) -> layers.put(find(BuiltInRegistries.BLOCK, name), layer));
		layers.remove(null);
	}

	/** Tags come from the server, so with another one, or after it read its data packs again, they may be others. */
	public static void tagsChanged() {
		TAG_CHANGES.incrementAndGet();
	}

	/** @return true if blocks have other numbers now */
	boolean refresh() {
		int changes = TAG_CHANGES.get();
		if (seenChanges == changes) {
			return false;
		}
		seenChanges = changes;
		var before = blocks;
		blocks = numbers(ids);
		return !blocks.equals(before);
	}

	/** Whether blocks have the same numbers and layers in both, so that their meshes are the same as well. */
	boolean isSameForBlocks(PackIds other) {
		return layers.equals(other.layers) && blocks.equals(other.blocks);
	}

	private static Map<BlockState, Integer> numbers(Ids ids) {
		var numbers = new HashMap<BlockState, Integer>();
		for (var rule : ids.blocks) {
			for (var block : blocks(rule)) {
				for (var state : block.getStateDefinition().getPossibleStates()) {
					if (fits(state, rule.properties())) {
						numbers.putIfAbsent(state, rule.id());
					}
				}
			}
		}
		return numbers;
	}

	private static List<Block> blocks(Ids.Rule rule) {
		var id = ResourceLocation.tryParse(rule.name());
		if (id == null) {
			return List.of();
		}
		if (rule.tag()) {
			return BuiltInRegistries.BLOCK.getTag(TagKey.create(Registries.BLOCK, id))
					.map(tag -> tag.stream().map(holder -> holder.value()).toList())
					.orElse(List.of());
		}
		var block = find(BuiltInRegistries.BLOCK, rule.name());
		return block == null ? List.of() : List.of(block);
	}

	/** Null if there is no such thing, registries with a default would give that one. */
	private static <T> T find(Registry<T> registry, String name) {
		var id = ResourceLocation.tryParse(name);
		return id != null && registry.containsKey(id) ? registry.get(id) : null;
	}

	private static boolean fits(BlockState state, Map<String, String> properties) {
		for (var entry : properties.entrySet()) {
			var property = state.getBlock().getStateDefinition().getProperty(entry.getKey());
			if (property == null || !entry.getValue().equals(name(state, property))) {
				return false;
			}
		}
		return true;
	}

	private static <T extends Comparable<T>> String name(BlockState state, Property<T> property) {
		return property.getName(state.getValue(property));
	}

	/** -1 for blocks that the pack does not name. */
	int block(BlockState state) {
		return blocks.getOrDefault(state, UNKNOWN);
	}

	/** The layer that the pack wants, or null. */
	String layer(BlockState state) {
		return layers.get(state.getBlock());
	}

	int item(Item item) {
		return items.computeIfAbsent(item, any -> item(BuiltInRegistries.ITEM.getKey(any).toString()));
	}

	/** Also for things that are no items, like the trims of armor. */
	int item(String name) {
		return ids.items.getOrDefault(name, UNKNOWN);
	}

	int entity(EntityType<?> type) {
		return entities.computeIfAbsent(type, any -> entity(BuiltInRegistries.ENTITY_TYPE.getKey(any).toString()));
	}

	/** @param camera who looks at the world, packs may tell him apart from other players */
	int entity(Entity entity, Entity camera) {
		if (entity == camera && ids.entities.containsKey("minecraft:current_player")) {
			return entity("minecraft:current_player");
		}
		if (entity instanceof ZombieVillager villager && villager.isConverting()
				&& ids.entities.containsKey("minecraft:zombie_villager_converting")) {
			return entity("minecraft:zombie_villager_converting");
		}
		return entity(entity.getType());
	}

	/** Also for things that are no entities, like "minecraft:entity_shadow". */
	int entity(String name) {
		return ids.entities.getOrDefault(name, UNKNOWN);
	}

	/** @param owner the number of whom the name belongs to, for packs that do not tell names apart */
	int nameTag(int owner) {
		return ids.entities.getOrDefault("minecraft:name_tag", owner);
	}
}
