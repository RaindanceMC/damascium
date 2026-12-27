package de.raindancer118.damascium.ui;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.client.gui.components.debug.DebugScreenDisplayer;
import net.minecraft.client.gui.components.debug.DebugScreenEntry;

/** Remembers what the entries of the debug screen say, so that it can be read before it changes. */
public final class CalmDebug {
	static final long REFRESH = 250_000_000;

	private final Map<DebugScreenEntry, DebugEntry> said = new HashMap<>();
	private long lastTime;

	/**
	 * @param now in nanoseconds
	 * @param ask lets the entry say what is true now
	 */
	public void show(DebugScreenEntry entry, DebugScreenDisplayer into, long now, Consumer<DebugScreenDisplayer> ask) {
		if (now - lastTime > REFRESH) {
			// All at once, or numbers that belong together would not match
			said.clear();
			lastTime = now;
		}
		var notes = said.get(entry);
		if (notes == null) {
			notes = new DebugEntry();
			ask.accept(notes);
			said.put(entry, notes);
		}
		notes.repeat(into);
	}
}
