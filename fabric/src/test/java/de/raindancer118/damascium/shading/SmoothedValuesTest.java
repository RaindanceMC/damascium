package de.raindancer118.damascium.shading;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;
import org.junit.jupiter.api.Test;

class SmoothedValuesTest {
	private final SmoothedValues before = new SmoothedValues(() -> 1F);
	private final SmoothedValues after = new SmoothedValues(() -> 1F);

	/** Half of the way in a second, wherever the last version of the pack was. */
	@Test
	void goesOnWhereTheLastOneStopped() {
		before.add().follow(3, 10, 10, 1);
		before.add().follow(8, 10, 10, 1);
		var first = after.add();
		var second = after.add();
		after.continueFrom(before);
		assertEquals(4, first.follow(5, 10, 10, 1), 1e-6);
		assertEquals(4, second.follow(0, 10, 10, 1), 1e-6);
	}

	@Test
	void beginsAnewIfThereAreOthers() {
		before.add().follow(3, 10, 10, 1);
		before.add().follow(3, 10, 10, 1);
		var value = after.add();
		after.continueFrom(before);
		assertEquals(5, value.follow(5, 10, 10, 1));
	}

	@Test
	void thoseOfExpressionsBelongToThem() {
		Expression.read("smooth(1, 3, 10, 10)", Map.<String, Expression.Node>of()::get, before).get();
		var node = Expression.read("smooth(1, 5, 10, 10)", Map.<String, Expression.Node>of()::get, after);
		after.continueFrom(before);
		assertEquals(4, node.get()[0], 1e-6);
	}
}
