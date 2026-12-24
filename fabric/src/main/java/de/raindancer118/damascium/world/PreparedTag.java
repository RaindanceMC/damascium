package de.raindancer118.damascium.world;

import com.google.common.collect.ForwardingMap;
import com.mojang.serialization.Codec;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;

/**
 * The content of a compound tag together with the object that Minecraft is going to make out of it. The thread that reads a chunk from its
 * file makes these objects, so that the server thread only has to pick them up. Theorems 18 and 27 of docs/proof/world.md.
 */
public final class PreparedTag extends ForwardingMap<String, Tag> {
	private final Map<String, Tag> tags;
	/** Null once somebody has taken it or changed the tag. Empty if Minecraft gets nothing out of the tag. */
	private Optional<?> result;

	private PreparedTag(Map<String, Tag> tags, Optional<?> result) {
		this.tags = tags;
		this.result = result;
	}

	/**
	 * Makes the containers with the blocks and biomes of all sections.
	 *
	 * @param chunk no other thread may have it yet
	 */
	public static void prepareSections(CompoundTag chunk, Codec<?> blocks, Codec<?> biomes) {
		var sections = chunk.getList("sections", Tag.TAG_COMPOUND);
		for (int i = 0; i < sections.size(); i++) {
			var section = sections.getCompound(i);
			prepare(section, "block_states", tag -> blocks.parse(NbtOps.INSTANCE, tag));
			prepare(section, "biomes", tag -> biomes.parse(NbtOps.INSTANCE, tag));
		}
	}

	/**
	 * Loads the structures that start in the chunk, which may read their templates from disk.
	 *
	 * @param chunk no other thread may have it yet
	 * @param isKnown whether there is a structure with this name
	 * @param load what Minecraft does with the start of each structure
	 */
	public static void prepareStructures(CompoundTag chunk, Predicate<String> isKnown, Function<CompoundTag, ?> load) {
		var starts = chunk.getCompound("structures").getCompound("starts");
		for (var name : List.copyOf(starts.getAllKeys())) {
			if (isKnown.test(name)) {
				prepare(starts, name, load);
			}
		}
	}

	private static void prepare(CompoundTag parent, String name, Function<CompoundTag, ?> make) {
		if (parent.contains(name, Tag.TAG_COMPOUND)) {
			var tag = parent.getCompound(name);
			Optional<?> result;
			try {
				result = Optional.ofNullable(make.apply(tag));
			} catch (RuntimeException broken) {
				// The server thread fails in the same way and reports it
				return;
			}
			parent.put(name, new CompoundTag(new PreparedTag(tag.tags, result)));
		}
	}

	/**
	 * Gives the prepared object away, once.
	 *
	 * @return null if there is none, empty if Minecraft gets nothing out of the tag
	 */
	public static Optional<?> take(Object tag) {
		if (tag instanceof CompoundTag compound && compound.tags instanceof PreparedTag prepared) {
			var result = prepared.result;
			prepared.result = null;
			return result;
		}
		return null;
	}

	/** All methods end up here. Those that Minecraft changes a tag with drop the result, too. */
	@Override
	protected Map<String, Tag> delegate() {
		return tags;
	}

	@Override
	public Tag put(String name, Tag tag) {
		result = null;
		return super.put(name, tag);
	}

	@Override
	public Tag remove(Object name) {
		result = null;
		return super.remove(name);
	}
}
