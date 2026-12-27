package de.raindancer118.damascium.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.gui.components.debug.DebugCustomRenderer;
import net.minecraft.client.gui.components.debug.DebugFact;
import net.minecraft.client.gui.components.debug.DebugGroup;
import net.minecraft.client.gui.components.debug.DebugScreenDisplayer;
import net.minecraft.client.gui.components.debug.DebugScreenEntry;
import org.junit.jupiter.api.Test;

class CalmDebugTest {
	private static final long START = 10_000_000_000L;

	private int asked;

	private final DebugScreenEntry entry = (into, level, client, server) -> {
		asked++;
		var lines = new ArrayList<>(List.of("a" + asked, "b"));
		into.addPriorityLine("first " + asked);
		into.addToGroup(null, lines);
		into.addToGroup(null, "line");
		into.addFactToGroup(null, "fact", fact -> fact.text("is ").value(asked));
		// Whoever writes it down has to copy it
		lines.clear();
	};

	private List<String> show(CalmDebug calm, long now) {
		var said = new ArrayList<String>();
		calm.show(entry, new Written(said), now, into -> entry.display(into, null, null, null));
		return said;
	}

	@Test
	void theSameUntilItIsTimeToAskAgain() {
		var calm = new CalmDebug();
		var direct = new ArrayList<String>();
		entry.display(new Written(direct), null, null, null);
		asked = 0;
		assertEquals(List.of("first 1", "[a1, b]", "line", "fact is 1"), direct);
		assertEquals(direct, show(calm, START));
		assertEquals(direct, show(calm, START + CalmDebug.REFRESH));
		assertEquals(1, asked);
		assertEquals(List.of("first 2", "[a2, b]", "line", "fact is 2"), show(calm, START + CalmDebug.REFRESH + 1));
	}

	private record Written(List<String> into) implements DebugScreenDisplayer {
		@Override
		public void addPriorityLine(String line) {
			into.add(line);
		}

		@Override
		public void addToGroup(DebugGroup group, Collection<String> lines) {
			into.add(lines.toString());
		}

		@Override
		public void addToGroup(DebugGroup group, String line) {
			into.add(line);
		}

		@Override
		public void addFactToGroup(DebugGroup group, String name, Consumer<DebugFact> builder) {
			var fact = new DebugFact();
			builder.accept(fact);
			into.add(name + " " + fact.result().getString());
		}

		@Override
		public void addToGroup(DebugGroup group, DebugCustomRenderer renderer) {
			into.add("renderer");
		}
	}
}
