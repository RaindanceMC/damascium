package de.raindancer118.damascium.world;

import com.google.common.collect.ForwardingMap;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.chunk.PalettedContainer;

/**
 * The content of a compound tag that is only made when somebody looks into it. The server thread copies the blocks of a chunk that has to
 * be
 * saved, and the thread that writes the file does the expensive packing. Theorem 14 of docs/proof/world.md.
 */
public final class LazyTag extends ForwardingMap<String, Tag> {
	/** Null once it has run. Guarded by this object. */
	private Supplier<Tag> packing;
	private volatile Map<String, Tag> tags;

	private LazyTag(Supplier<Tag> packing) {
		this.packing = packing;
	}

	/**
	 * @param pack makes a compound tag out of the copy of the container, on any thread
	 * @return a tag with the content that the container has now
	 */
	public static <T> CompoundTag pack(PalettedContainer<T> container, Function<PalettedContainer<T>, Tag> pack) {
		var copy = container.copy();
		return new CompoundTag(new LazyTag(() -> pack.apply(copy)));
	}

	@Override
	protected Map<String, Tag> delegate() {
		var known = tags;
		return known == null ? packNow() : known;
	}

	private synchronized Map<String, Tag> packNow() {
		if (tags == null) {
			tags = ((CompoundTag) packing.get()).tags;
			packing = null;
		}
		return tags;
	}
}
