package de.raindancer118.damascium.ui;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.gui.components.debug.DebugScreenDisplayer;
import net.minecraft.resources.Identifier;

/** What one entry of the debug screen says. */
final class DebugEntry implements DebugScreenDisplayer {
	private final List<Consumer<DebugScreenDisplayer>> lines = new ArrayList<>();

	void repeat(DebugScreenDisplayer into) {
		lines.forEach(line -> line.accept(into));
	}

	@Override
	public void addPriorityLine(String line) {
		lines.add(into -> into.addPriorityLine(line));
	}

	@Override
	public void addToGroup(Identifier group, Collection<String> text) {
		var copy = List.copyOf(text);
		lines.add(into -> into.addToGroup(group, copy));
	}

	@Override
	public void addToGroup(Identifier group, String line) {
		lines.add(into -> into.addToGroup(group, line));
	}

	@Override
	public void addLine(String line) {
		lines.add(into -> into.addLine(line));
	}
}
