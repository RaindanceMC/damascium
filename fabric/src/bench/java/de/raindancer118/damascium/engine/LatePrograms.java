package de.raindancer118.damascium.engine;

import java.util.HashSet;
import java.util.Set;
import java.util.TreeMap;

/** Which programs were compiled while somebody waited for the world or played already. {@link ProgramPreparation} should have had them. */
public final class LatePrograms {
	private static final Set<Program> OF_TESTS = new HashSet<>();
	private static Set<String> early = Set.of();

	private LatePrograms() {}

	public static void opensWorld() {
		early = Set.copyOf(Program.OWN.keySet());
	}

	/** Only the pixel comparison needs this one, so nobody has to have it ahead. */
	static Program ofTest(Program program) {
		OF_TESTS.add(program);
		return program;
	}

	public static void tell() {
		var late = new TreeMap<>(Program.OWN);
		late.keySet().removeAll(early);
		late.values().removeAll(OF_TESTS);
		System.out.println("DUEL programs %d ahead, %d late: %s".formatted(early.size(), late.size(), String.join("; ", late.keySet())));
	}
}
