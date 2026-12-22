package de.raindancer118.damascium.shaders;

import java.util.ArrayList;
import java.util.List;

/** What is odd in a pack but does not keep it from running. Programs are built on several threads, all write here. */
public final class Warnings {
	private static final int MOST = 200;

	private final List<String> texts = new ArrayList<>();

	synchronized void add(String text) {
		if (texts.size() < MOST && !texts.contains(text)) {
			texts.add(text);
		}
	}

	public synchronized List<String> all() {
		return List.copyOf(texts);
	}
}
