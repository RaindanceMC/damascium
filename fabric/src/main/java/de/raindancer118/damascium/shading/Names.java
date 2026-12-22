package de.raindancer118.damascium.shading;

import de.raindancer118.damascium.shaders.Ids;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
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

/** The numbers that a pack gives to blocks, items and entities, looked up once per kind */
final class Names {
	private final Map<BlockState, Integer> blocks = new HashMap<>();
	private final Map<Item, Integer> items = new HashMap<>();
	private final Map<EntityType<?>, Integer> entities = new HashMap<>();
	private final Map<Block, String> layers = new HashMap<>();
	private final Ids ids;
	/** Block tags come from the server, everything has to be asked again when they change. */
	private final boolean tagged;

	Names(Ids ids) {
		this.ids = ids;
		tagged = ids.blocks.stream().anyMatch(Ids.Rule::tag);
		for (var rule : ids.blocks) {
			for (var block : blocks(rule)) {
				for (var state : block.getStateDefinition().getPossibleStates()) {
					if (fits(state, rule.properties())) {
						blocks.putIfAbsent(state, rule.id());
					}
				}
			}
		}
		ids.layers.forEach((name, layer) -> layers.put(find(BuiltInRegistries.BLOCK, name), layer));
		layers.remove(null);
	}

	boolean isTagged() {
		return tagged;
	}

	private static List<Block> blocks(Ids.Rule rule) {
		var id = ResourceLocation.tryParse(rule.name());
		if (id == null) {
			return List.of();
		}
		if (rule.tag()) {
			return BuiltInRegistries.BLOCK.getTag(TagKey.create(Registries.BLOCK, id)).map(tag -> tag.stream().map(holder -> holder.value()).toList())
				.orElse(List.of());
		}
		var block = find(BuiltInRegistries.BLOCK, rule.name());
		return block == null ? List.of() : List.of(block);
	}

	/** Null if there is no such thing, registries with a default would give that one */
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

	/** -1 for blocks that the pack does not name */
	int block(BlockState state) {
		return blocks.getOrDefault(state, -1);
	}

	/** The layer that the pack wants, or null */
	String layer(BlockState state) {
		return layers.get(state.getBlock());
	}

	int item(Item item) {
		return items.computeIfAbsent(item, any -> item(BuiltInRegistries.ITEM.getKey(any).toString()));
	}

	/** Also for things that are no items, like the trims of armor */
	int item(String name) {
		return ids.items.getOrDefault(name, -1);
	}

	int entity(EntityType<?> type) {
		return entities.computeIfAbsent(type, any -> entity(BuiltInRegistries.ENTITY_TYPE.getKey(any).toString()));
	}

	/** @param camera who looks at the world, packs may tell him apart from other players */
	int entity(Entity entity, Entity camera) {
		if (entity == camera && ids.entities.containsKey("minecraft:current_player")) {
			return entity("minecraft:current_player");
		}
		if (entity instanceof ZombieVillager villager && villager.isConverting() && ids.entities.containsKey("minecraft:zombie_villager_converting")) {
			return entity("minecraft:zombie_villager_converting");
		}
		return entity(entity.getType());
	}

	/** Also for things that are no entities, like "minecraft:entity_shadow" */
	int entity(String name) {
		return ids.entities.getOrDefault(name, -1);
	}
}
