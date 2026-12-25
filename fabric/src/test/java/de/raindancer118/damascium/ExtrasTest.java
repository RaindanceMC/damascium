package de.raindancer118.damascium;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.raindancer118.damascium.effects.Living;
import java.lang.reflect.Modifier;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ExtrasTest {
	@TempDir
	Path folder;

	private Settings fresh() {
		return new Settings(folder.resolve("damascium.properties"));
	}

	private static Map<String, Object> all(Settings settings) {
		var all = new TreeMap<String, Object>();
		Arrays.stream(Settings.class.getFields()).filter(field -> !Modifier.isStatic(field.getModifiers()))
				.forEach(field -> all.put(field.getName(), settings.value(field.getName())));
		all.remove("extrasMix");
		return all;
	}

	private Settings mixed() {
		var settings = fresh();
		settings.pollen = true;
		settings.fireflies = 175;
		settings.bendingCapes = true;
		settings.christmasChests = 2;
		return settings;
	}

	@Test
	void theSameMixComesBack() {
		var settings = mixed();
		var before = all(settings);
		Extras.turnOff(settings);
		assertFalse(Extras.isAnyOn(settings));
		assertEquals(Living.NONE, Living.of(settings));
		Extras.bringBack(settings);
		assertEquals(before, all(settings));
	}

	@Test
	void theMixSurvivesARestart() {
		var settings = mixed();
		var before = all(settings);
		Extras.turnOff(settings);
		settings.save();
		var later = fresh();
		assertFalse(Extras.isAnyOn(later));
		assertTrue(Extras.needEffects(later));
		Extras.bringBack(later);
		assertEquals(before, all(later));
	}

	/** Whatever they are set to. */
	@Test
	void nothingElseIsTouched() {
		var settings = fresh();
		for (var other : all(settings).entrySet()) {
			if (!Extras.PLAIN.containsKey(other.getKey())) {
				var value = other.getValue();
				settings.put(other.getKey(),
						value instanceof Boolean on ? String.valueOf(!on) : value instanceof Integer n ? String.valueOf(n - 1) : "x");
			}
		}
		settings.keepWithinReason();
		var before = all(settings);
		before.keySet().removeAll(Extras.PLAIN.keySet());
		Extras.turnOff(settings);
		var off = all(settings);
		off.keySet().removeAll(Extras.PLAIN.keySet());
		assertEquals(before, off);
		Extras.bringBack(settings);
		var on = all(settings);
		on.keySet().removeAll(Extras.PLAIN.keySet());
		assertEquals(before, on);
	}

	@Test
	void nothingAboutSpeedBelongsToThem() {
		for (var part : Preset.class.getRecordComponents()) {
			assertFalse(Extras.PLAIN.containsKey(part.getName()), part.getName());
		}
		for (var name : new String[] {"renderer", "batching", "memory", "hiddenMobs", "threads", "framesAhead", "livingAmount",
			"livingReach"}) {
			assertFalse(Extras.PLAIN.containsKey(name), name);
		}
	}

	@Test
	void whatIsTurnedOnMeanwhileIsNotLostAndLosesNothing() {
		var settings = mixed();
		Extras.turnOff(settings);
		settings.skinDepth = true;
		settings.fireflies = 25;
		Extras.turnOff(settings);
		assertFalse(Extras.isAnyOn(settings));
		Extras.bringBack(settings);
		assertTrue(settings.skinDepth && settings.pollen && settings.bendingCapes);
		assertEquals(25, settings.fireflies);
	}

	@Test
	void withoutAMixItIsThatOfANewInstallation() {
		var settings = fresh();
		Living.NONE.apply(settings);
		assertFalse(Extras.needEffects(settings));
		Extras.bringBack(settings);
		assertEquals(Living.SOME, Living.of(settings));
	}

	@Test
	void nonsenseInTheFileDoesNoHarm() {
		var settings = fresh();
		Living.NONE.apply(settings);
		settings.extrasMix = "threads=9,,pollen,fireflies=many,moths=true,fallingLeaves=9999";
		Extras.bringBack(settings);
		assertEquals(0, settings.threads);
		assertEquals(0, settings.fireflies);
		assertEquals(300, settings.fallingLeaves);
		assertTrue(settings.moths);
		assertEquals("", settings.extrasMix);
	}
}
