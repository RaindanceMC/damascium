package de.raindancer118.damascium.start;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.mojang.datafixers.util.Pair;
import java.util.ArrayList;
import java.util.Random;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.biome.Climate;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Whoever asks which biome belongs to a climate gets the right answer, however early. */
class ClimateTest {
	@BeforeAll
	static void minecraft() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	private static Climate.Parameter some(Random random) {
		float from = random.nextFloat() * 4 - 2;
		return Climate.Parameter.span(from, Math.min(2, from + random.nextFloat() / 4));
	}

	@ParameterizedTest
	@ValueSource(ints = {10, 999, 1000, 7000})
	void findsTheNearestEntry(int count) {
		var random = new Random(count);
		var entries = new ArrayList<Pair<Climate.ParameterPoint, Integer>>();
		for (int i = 0; i < count; i++) {
			entries.add(Pair.of(new Climate.ParameterPoint(some(random), some(random), some(random), some(random), some(random),
					some(random), random.nextInt(100)), i));
		}
		var list = new Climate.ParameterList<>(entries);
		for (int i = 0; i < 300; i++) {
			var target = Climate.target(random.nextFloat() * 4 - 2, random.nextFloat() * 4 - 2, random.nextFloat() * 4 - 2,
					random.nextFloat() * 4 - 2, random.nextFloat() * 4 - 2,
					random.nextFloat() * 4 - 2);
			long found = entries.get(list.findValue(target)).getFirst().fitness(target);
			assertEquals(entries.get(list.findValueBruteForce(target)).getFirst().fitness(target), found);
		}
	}
}
