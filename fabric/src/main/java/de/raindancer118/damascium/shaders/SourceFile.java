package de.raindancer118.damascium.shaders;

import java.util.ArrayList;

/** A text file of the pack, as its lines without the breaks between them. */
record SourceFile(String path, String[] lines) {
	static SourceFile of(String path, String text) {
		return new SourceFile(path, splitLines(text));
	}

	/** A line break at the end does not begin another line. */
	static String[] splitLines(String text) {
		var lines = new ArrayList<String>();
		int n = text.length();
		int start = n > 0 && text.charAt(0) == '\uFEFF' ? 1 : 0;
		for (int i = start; i < n; i++) {
			char c = text.charAt(i);
			if (c == '\n' || c == '\r') {
				lines.add(text.substring(start, i));
				if (c == '\r' && i + 1 < n && text.charAt(i + 1) == '\n') {
					i++;
				}
				start = i + 1;
			}
		}
		if (start < n) {
			lines.add(text.substring(start));
		}
		return lines.toArray(new String[0]);
	}
}
