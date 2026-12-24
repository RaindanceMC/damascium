package de.raindancer118.damascium.world;

import com.google.common.collect.ForwardingSet;
import it.unimi.dsi.fastutil.objects.ObjectOpenCustomHashSet;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.world.ticks.ScheduledTick;

/**
 * The set of all scheduled ticks of a chunk, filled when somebody asks it for the first time. Minecraft makes a copy of every stored tick
 * for it while a chunk is loaded, although most chunks are too far away for anything in them to tick. Theorem 15 of docs/proof/world.md.
 */
public final class DueTicks extends ForwardingSet<ScheduledTick<?>> {
	/** Implemented by {@code LevelChunkTicks}. */
	public interface Source {
		void damascium$forEachTick(Consumer<ScheduledTick<?>> action);
	}

	private final Source source;
	/** Null until the first question. */
	private Set<ScheduledTick<?>> ticks;

	public DueTicks(Source source) {
		this.source = source;
	}

	@Override
	protected Set<ScheduledTick<?>> delegate() {
		if (ticks == null) {
			ticks = new ObjectOpenCustomHashSet<>(ScheduledTick.UNIQUE_TICK_HASH);
			source.damascium$forEachTick(ticks::add);
		}
		return ticks;
	}
}
