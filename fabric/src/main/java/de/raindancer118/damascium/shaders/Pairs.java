package de.raindancer118.damascium.shaders;

import java.io.IOException;
import java.io.StringReader;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Properties;

/** Reads the .properties format and keeps the order, because the first of two block ids wins. */
final class Pairs {
	private Pairs() {}

	/** @return the keys with their values, a later value replaces an earlier one at its place */
	static Map<String, String> read(String text) {
		var pairs = new LinkedHashMap<String, String>();
		try {
			new Properties() {
				@Override
				public synchronized Object put(Object key, Object value) {
					return pairs.put((String) key, (String) value);
				}
			}.load(new StringReader(text));
		} catch (IOException impossible) {
			throw new IllegalStateException(impossible);
		} catch (IllegalArgumentException broken) {
			throw new PackException("Broken \\u in a .properties file", broken);
		}
		return pairs;
	}
}
