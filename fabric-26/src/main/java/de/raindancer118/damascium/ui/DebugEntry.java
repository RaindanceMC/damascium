package de.raindancer118.damascium.ui;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.gui.components.debug.DebugCustomRenderer;
import net.minecraft.client.gui.components.debug.DebugFact;
import net.minecraft.client.gui.components.debug.DebugGroup;
import net.minecraft.client.gui.components.debug.DebugScreenDisplayer;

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
	public void addToGroup(DebugGroup group, Collection<String> text) {
		var copy = List.copyOf(text);
		lines.add(into -> into.addToGroup(group, copy));
	}

	@Override
	public void addToGroup(DebugGroup group, String line) {
		lines.add(into -> into.addToGroup(group, line));
	}

	@Override
	public void addFactToGroup(DebugGroup group, String name, Consumer<DebugFact> builder) {
		var fact = new DebugFact();
		builder.accept(fact);
		var text = fact.result();
		lines.add(into -> into.addFactToGroup(group, name, again -> again.text(text)));
	}

	@Override
	public void addToGroup(DebugGroup group, DebugCustomRenderer renderer) {
		lines.add(into -> into.addToGroup(group, renderer));
	}
}
