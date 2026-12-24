package de.raindancer118.damascium.world;

import com.google.common.collect.ForwardingSet;
import it.unimi.dsi.fastutil.objects.ObjectOpenCustomHashSet;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.world.ticks.ScheduledTick;

/** Which places of a chunk have a tick coming, gathered as soon as somebody asks. See docs/proof/world.md, theorem 15. */
public final class DueTicks extends ForwardingSet<ScheduledTick<?>> {
	/** Has all ticks of a chunk. */
	public interface Source {
		void damascium$gather(Consumer<ScheduledTick<?>> to);
	}

	private final Source source;
	private Set<ScheduledTick<?>> all;

	public DueTicks(Source source) {
		this.source = source;
	}

	@Override
	protected Set<ScheduledTick<?>> delegate() {
		if (all == null) {
			all = new ObjectOpenCustomHashSet<>(ScheduledTick.UNIQUE_TICK_HASH);
			source.damascium$gather(all::add);
		}
		return all;
	}
}
