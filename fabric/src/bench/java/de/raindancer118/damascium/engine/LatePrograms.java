package de.raindancer118.damascium.engine;

import java.util.Set;
import java.util.TreeSet;

/** Which programs were compiled while somebody waited for the world or played already. {@link ProgramPreparation} should have had them. */
public final class LatePrograms {
	private static Set<String> early = Set.of();

	private LatePrograms() {}

	public static void opensWorld() {
		early = Set.copyOf(Program.OWN.keySet());
	}

	public static void tell() {
		var late = new TreeSet<>(Program.OWN.keySet());
		late.removeAll(early);
		System.out.printf("DUEL programs %d ahead, %d late: %s%n", early.size(), late.size(), String.join("; ", late));
	}
}
