package de.raindancer118.damascium.helpers;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.item.ItemStack;

/** What was picked up during the last seconds. More of the same counts together. */
final class Pickups {
	private static final long SHOWN_NANOS = 4_000_000_000L;
	private static final long FADING_NANOS = 700_000_000;
	private static final int MOST = 8;

	static final class Pickup {
		final ItemStack item;
		int count;
		private long last;

		private Pickup(ItemStack item) {
			this.item = item;
		}

		/** From 1 down to 0 at the end. */
		float strength(long now) {
			return Math.clamp((float) (last + SHOWN_NANOS - now) / FADING_NANOS, 0F, 1F);
		}
	}

	/** The latest come first. */
	private final List<Pickup> all = new ArrayList<>();

	void add(ItemStack item, int count, long now) {
		visible(now);
		var pickup = all.stream().filter(one -> ItemStack.isSameItemSameComponents(one.item, item)).findFirst()
				.orElseGet(() -> new Pickup(item.copyWithCount(1)));
		all.remove(pickup);
		all.addFirst(pickup);
		pickup.count += count;
		pickup.last = now;
		if (all.size() > MOST) {
			all.removeLast();
		}
	}

	List<Pickup> visible(long now) {
		all.removeIf(pickup -> now - pickup.last > SHOWN_NANOS);
		return all;
	}
}
