package de.raindancer118.damascium.shaders;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import org.junit.jupiter.api.Test;

class OptionsTest {
	private final Warnings warnings = new Warnings();

	private Options options(String source, Map<String, String> saved) {
		return new Options(List.of(SourceFile.of("/a.glsl", source)), saved, warnings);
	}

	private String applied(String source, Map<String, String> saved) {
		return String.join("\n", options(source, saved).apply(SourceFile.of("/a.glsl", source), new LiveOptions()).lines());
	}

	@Test
	void findsSwitches() {
		var options = options("""
				#define ON // Turns it on
				//#define OFF
				  // #define SPACES   //  a [b] c
				#define NEVER_ASKED
				#define WITH_VALUE 1
				#ifdef ON
				#ifndef OFF
				#ifdef SPACES
				""", Map.of());
		assertEquals(List.of("ON", "OFF", "SPACES"), options.all().stream().map(Option::name).toList());
		assertEquals("true", options.value("ON"));
		assertEquals("Turns it on", options.get("ON").comment());
		assertEquals("false", options.value("OFF"));
		assertEquals("a [b] c", options.get("SPACES").comment());
		assertNull(options.value("NEVER_ASKED"));
	}

	@Test
	void findsValues() {
		var options = options("""
				#define SIZE 1.50 //[1.00 1.50 2.00] How big
				#define MISSING -3 // [1 2]
				#define NAMED HIGH // [LOW HIGH]
				#define NO_LIST 3 // just a comment
				#define EXPRESSION 1 + 2 // [1 2]
				const int shadowMapResolution = 2048; // [1024 2048]
				const float sunPathRotation = -40.0;//[-40.0 0.0]
				const int unknownName = 5; // [5 6]
				const bool shadowHardwareFiltering = true;
				""", Map.of());
		assertEquals(List.of("SIZE", "MISSING", "NAMED", "shadowMapResolution", "sunPathRotation", "shadowHardwareFiltering"),
				options.all().stream().map(Option::name).toList());
		assertEquals(new Option("SIZE", false, false, "1.50", List.of("1.00", "1.50", "2.00"), "How big"), options.get("SIZE"));
		assertEquals(List.of("1", "2", "-3"), options.get("MISSING").values());
		assertTrue(options.get("shadowHardwareFiltering").toggle());
	}

	@Test
	void writesTheChosenValuesIntoTheSource() {
		String source = """
				#define SIZE 1.50 //[1.00 1.50 2.00]
				#define ON
				//#define OFF // Comment
				const float sunPathRotation = -40.0; // [-40.0 0.0]
				#ifdef ON
				#ifdef OFF
				float size = SIZE;
				""";
		assertEquals("""
				#define SIZE 2.00
				//#define ON
				#define OFF // Comment
				const float sunPathRotation = 0.0; // [-40.0 0.0]
				#ifdef ON
				#ifdef OFF
				float size = SIZE;""", applied(source, Map.of("SIZE", "2.00", "ON", "false", "OFF", "true", "sunPathRotation", "0.0")));
	}

	@Test
	void valuesCanChangeLater() {
		var options = options("#define SIZE 2 // [1 2 3]\n#define COUNT 5 // [5 6]\n", Map.of("SIZE", "3"));
		options.change(Map.of("COUNT", "6", "UNKNOWN", "1"));
		assertEquals(Map.of("SIZE", "3", "COUNT", "6"), options.changed());
		options.change(Map.of("SIZE", "2"));
		assertEquals("2", options.value("SIZE"));
		assertEquals(Map.of("COUNT", "6"), options.changed());
	}

	@Test
	void leavesAFileAloneIfNothingChanged() {
		var file = SourceFile.of("/a.glsl", "#define A 1 // [1 2]\n");
		assertSame(file, new Options(List.of(file), Map.of("A", "1", "B", "7"), warnings).apply(file, new LiveOptions()));
	}

	@Test
	void ignoresWhatCannotBeAValue() {
		String source = "#define A 1 // [1 2]\n#define B\n#ifdef B\n";
		var options = options(source, Map.of("A", "2\n#include \"/etc/passwd\"", "B", "maybe"));
		assertTrue(options.changed().isEmpty());
	}

	@Test
	void twoDefaultsMakeNoOption() {
		var options = options("#define A 1 // [1 2]\n#define A 2 // [1 2]\n#define B 1 // [1 2]\n#define B 1 // [1 2] described\n",
				Map.of());
		assertNull(options.get("A"));
		assertEquals("described", options.get("B").comment());
		assertEquals(1, warnings.all().size());
	}

	@Test
	void propertiesSeeSwitchesThatAreOnAndAllValues() {
		var macros = new Macros();
		options("#define ON\n//#define OFF\n#define A 3 // [3 4]\n#ifdef ON\n#ifdef OFF\n", Map.of("A", "4")).defineIn(macros);
		assertEquals("1", macros.get("ON").body[0].text());
		assertNull(macros.get("OFF"));
		assertEquals("4", macros.get("A").body[0].text());
	}

	/** Whatever is chosen, reading the changed file again finds it as the new default. */
	@Test
	void chosenValuesAreFoundAgain() {
		var random = new Random(1);
		for (int round = 0; round < 300; round++) {
			var source = new StringBuilder();
			var saved = new HashMap<String, String>();
			int count = 1 + random.nextInt(8);
			for (int i = 0; i < count; i++) {
				String space = " ".repeat(random.nextInt(3));
				if (random.nextBoolean()) {
					boolean on = random.nextBoolean();
					source.append(space).append(on ? "" : "//" + space).append("#define T").append(i)
							.append(random.nextBoolean() ? " // text" : space)
							.append("\n#ifdef T").append(i).append("\n#endif\n");
					saved.put("T" + i, String.valueOf(random.nextBoolean()));
				} else {
					source.append(space).append("#define V").append(i).append(' ').append(random.nextInt(5)).append(space).append("//")
							.append(space)
							.append("[0 1 2 3 4]\n");
					saved.put("V" + i, String.valueOf(random.nextInt(5)));
				}
			}
			var file = SourceFile.of("/a.glsl", source.toString());
			var options = new Options(List.of(file), saved, warnings);
			var changed = options.apply(file, new LiveOptions());
			var macros = new Macros();
			Preprocessor.glsl(Unit.glsl(changed, warnings), path -> null, macros, warnings);
			for (var chosen : saved.entrySet()) {
				assertNotNull(options.get(chosen.getKey()), source.toString());
				assertEquals(chosen.getValue(), options.value(chosen.getKey()), source.toString());
			}
			String check = String.join("\n", changed.lines());
			for (var chosen : saved.entrySet()) {
				String name = chosen.getKey();
				if (name.startsWith("T")) {
					check += "\n#ifdef " + name + "\n" + name + "=true\n#else\n" + name + "=false\n#endif";
				} else {
					check += "\n#if " + name + " == " + chosen.getValue() + "\n" + name + "=" + chosen.getValue() + "\n#endif";
				}
			}
			// The names in the text are macros themselves, only what follows the "=" is left of them for sure
			var result = Token.print(
					Preprocessor.glsl(Unit.glsl(SourceFile.of("/b.glsl", check), warnings), path -> null, macros, warnings).tokens());
			assertEquals(saved.size(), result.chars().filter(c -> c == '=').count(), check);
			for (var chosen : saved.entrySet()) {
				if (chosen.getKey().startsWith("T")) {
					assertTrue(result.contains("=" + chosen.getValue()), check);
				}
			}
		}
	}
}
