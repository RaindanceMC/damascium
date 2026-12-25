package de.raindancer118.damascium.shading;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import de.raindancer118.damascium.shaders.PackException;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ExpressionTest {
	private static final float SECONDS = 0.1F;
	private static final float[] MATRIX = {0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15};
	private int asked;
	private final Map<String, Expression.Node> names = Map.of("place", () -> new float[] {1, 2, 3}, "matrix", () -> MATRIX, "steps",
			() -> new float[] {++asked});

	private Expression.Node read(String text) {
		return Expression.read(text, names::get, new SmoothedValues(() -> SECONDS));
	}

	private float number(String text) {
		return read(text).get()[0];
	}

	@Test
	void calculatesLikeInSchool() {
		assertEquals(7, number("1 + 2 * 3"));
		assertEquals(9, number("(1 + 2) * 3"));
		assertEquals(-2, number("-place.y"));
		assertEquals(1, number("1 < 2 && 3 >= 3"));
		assertEquals(5, number("if(0 > 1, 4, place.x == 1, 5, 6)"));
		assertEquals(1, number("in(3, 1, 2, 3)"));
	}

	@Test
	void minusZeroIsZero() {
		assertEquals(1, number("-0.0 == 0.0"));
		assertEquals(0, number("-0.0 != 0.0"));
	}

	@Test
	void takesVectorsApart() {
		assertEquals(3, number("place.b"));
		assertEquals(2, number("place.1"));
		assertArrayEquals(new float[] {4, 5, 6, 7}, read("matrix.y").get());
		assertEquals(6, number("matrix.1.2"));
		assertThrows(PackException.class, () -> read("place.k"));
	}

	@Test
	void anySizeGoesWithAnyOther() {
		assertEquals(15, read("abs(matrix)").get()[15]);
		assertArrayEquals(new float[] {2, 4, 3}, read("vec2(1, 2) + place").get());
		assertArrayEquals(new float[] {2, 3, 4}, read("1 + place").get());
	}

	@Test
	void asksOnlyOnce() {
		number("abs(steps)");
		assertEquals(1, asked);
		number("between(steps, 0, 9)");
		assertEquals(2, asked);
		number("mix(0, 1, steps)");
		assertEquals(3, asked);
	}

	@Test
	void smoothTakesANumberInFrontAsAName() {
		assertEquals(2, number("smooth(1, place.y)"));
		assertEquals(1, number("smooth(place.x, 5, 7)"));
		assertEquals(3, number("smooth(8, place.z, 5, 7)"));
	}

	@Test
	void knowsTheRareOnes() {
		assertEquals(0, number("edge(2, 1)"));
		assertEquals(1, number("edge(2, 2)"));
		assertEquals(-1, number("toInt(-1.7)"));
		assertEquals(4, number("randomInt(4, 5)"));
		assertEquals(1, number("1 \u2264 1"));
	}

	@Test
	void brokenOnesDoNotBreakTheGame() {
		assertThrows(PackException.class, () -> read("(".repeat(100000)));
		assertThrows(PackException.class, () -> read("1" + "+1".repeat(100000)));
		assertThrows(PackException.class, () -> read("nobody"));
		assertThrows(PackException.class, () -> read("1 +"));
	}
}
