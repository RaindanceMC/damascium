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

/** The content of a tag together with what somebody will make out of it. See docs/proof/world.md, theorems 18 and 27. */
public final class PreparedTag extends ForwardingMap<String, Tag> {
	private final Map<String, Tag> tags;
	/** Null once it is gone, or if it no longer fits. */
	private Optional<?> result;

	private PreparedTag(Map<String, Tag> tags, Optional<?> result) {
		this.tags = tags;
		this.result = result;
	}

	/** @param chunk nobody else may have it yet */
	public static void prepare(CompoundTag chunk, Codec<?> blocks, Codec<?> biomes) {
		var sections = chunk.getList("sections", Tag.TAG_COMPOUND);
		for (int i = 0; i < sections.size(); i++) {
			var section = sections.getCompound(i);
			prepare(section, "block_states", packed -> blocks.parse(NbtOps.INSTANCE, packed));
			prepare(section, "biomes", packed -> biomes.parse(NbtOps.INSTANCE, packed));
		}
	}

	/**
	 * @param chunk nobody else may have it yet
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
			var packed = parent.getCompound(name);
			Optional<?> result;
			try {
				result = Optional.ofNullable(make.apply(packed));
			} catch (RuntimeException broken) {
				// The server thread finds the same and reports it
				return;
			}
			parent.put(name, new CompoundTag(new PreparedTag(packed.tags, result)));
		}
	}

	/** @return null if nobody has prepared anything, or if it is gone. Empty if Minecraft gets nothing out of it */
	public static Optional<?> take(Object tag) {
		if (tag instanceof CompoundTag compound && compound.tags instanceof PreparedTag sooner) {
			var result = sooner.result;
			sooner.result = null;
			return result;
		}
		return null;
	}

	/** Whoever wants to change something gets here, but most only want to read. */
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
