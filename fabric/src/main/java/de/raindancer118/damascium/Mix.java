package de.raindancer118.damascium;

import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

/** Several settings in one line of the file: name=value,name=value. */
final class Mix {
	private Mix() {}

	static String write(Map<String, String> values) {
		return values.entrySet().stream().map(value -> value.getKey() + "=" + value.getValue()).collect(Collectors.joining(","));
	}

	/** Leaves out what is no such pair, the file can be edited by hand. */
	static Map<String, String> read(String text) {
		var values = new TreeMap<String, String>();
		for (var part : text.split(",")) {
			var pair = part.split("=", 2);
			if (pair.length == 2) {
				values.put(pair[0], pair[1]);
			}
		}
		return values;
	}
}
