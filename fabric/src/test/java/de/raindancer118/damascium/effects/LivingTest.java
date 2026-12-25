package de.raindancer118.damascium.effects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.raindancer118.damascium.Settings;
import java.lang.reflect.RecordComponent;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LivingTest {
	@TempDir
	Path folder;

	private Settings fresh() {
		return new Settings(folder.resolve("none.properties"));
	}

	@Test
	void everyStepSetsAllItKnows() {
		var settings = fresh();
		for (var step : List.of(Living.ALL, Living.NONE, Living.SOME)) {
			step.apply(settings);
			assertEquals(step, Living.of(settings));
			assertEquals(step != Living.NONE, Living.isAnyOn(settings));
		}
	}

	@Test
	void allIsReallyAll() throws ReflectiveOperationException {
		for (var part : Living.class.getRecordComponents()) {
			assertTrue(isOn(part, Living.ALL), part.getName());
			assertFalse(isOn(part, Living.NONE), part.getName());
		}
	}

	private static boolean isOn(RecordComponent part, Living living) throws ReflectiveOperationException {
		var value = part.getAccessor().invoke(living);
		return value instanceof Integer number ? number > 0 : (Boolean) value;
	}

	@Test
	void eachCanBeTheOnlyOne() {
		for (var name : Living.names()) {
			var only = Living.only(name);
			for (var other : Living.names()) {
				assertEquals((other.equals(name) ? Living.ALL : Living.NONE).value(other), only.value(other), name + " and " + other);
			}
		}
	}

	@Test
	void oneIsEnoughToNeedTheMixins() {
		var settings = fresh();
		Living.NONE.apply(settings);
		settings.moths = true;
		assertTrue(Living.isAnyOn(settings));
	}
}
