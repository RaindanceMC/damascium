package de.raindancer118.damascium.world;

import com.google.common.collect.ForwardingMap;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import java.util.Map;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;

/** The content of a tag together with what somebody will make out of it. See docs/proof/world.md, theorem 18. */
public final class Sooner extends ForwardingMap<String, Tag> {
	private final Map<String, Tag> tags;
	private DataResult<?> result;

	private Sooner(Map<String, Tag> tags, DataResult<?> result) {
		this.tags = tags;
		this.result = result;
	}

	/** @param chunk nobody else may have it yet */
	public static void prepare(CompoundTag chunk, Codec<?> blocks, Codec<?> biomes) {
		var sections = chunk.getList("sections", Tag.TAG_COMPOUND);
		for (int i = 0; i < sections.size(); i++) {
			var section = sections.getCompound(i);
			prepare(section, "block_states", blocks);
			prepare(section, "biomes", biomes);
		}
	}

	private static void prepare(CompoundTag section, String name, Codec<?> codec) {
		if (section.contains(name, Tag.TAG_COMPOUND)) {
			var packed = section.getCompound(name);
			DataResult<?> result;
			try {
				result = codec.parse(NbtOps.INSTANCE, packed);
			} catch (RuntimeException broken) {
				// The server thread finds the same and reports it
				return;
			}
			section.put(name, new CompoundTag(new Sooner(packed.tags, result)));
		}
	}

	/** @return null if nobody has prepared anything, or if it is gone */
	public static DataResult<?> take(Object tag) {
		if (tag instanceof CompoundTag compound && compound.tags instanceof Sooner sooner) {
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
