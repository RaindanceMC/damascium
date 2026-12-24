package de.raindancer118.damascium.world;

import com.google.common.collect.ForwardingMap;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.chunk.PalettedContainer;

/** What a tag holds, worked out by whoever looks first. See docs/proof/world.md, theorem 14. */
public final class LazyTag extends ForwardingMap<String, Tag> {
	private Supplier<Tag> work;
	private volatile Map<String, Tag> done;

	private LazyTag(Supplier<Tag> work) {
		this.work = work;
	}

	/** @param pack makes a compound tag out of a container that nobody else has */
	public static <T> CompoundTag pack(PalettedContainer<T> container, Function<PalettedContainer<T>, Tag> pack) {
		var copy = container.copy();
		return new CompoundTag(new LazyTag(() -> pack.apply(copy)));
	}

	@Override
	protected Map<String, Tag> delegate() {
		var tags = done;
		return tags == null ? finish() : tags;
	}

	private synchronized Map<String, Tag> finish() {
		if (done == null) {
			done = ((CompoundTag) work.get()).tags;
			work = null;
		}
		return done;
	}
}
