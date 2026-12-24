package de.raindancer118.damascium.models;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Every expression is worked out twice: with numbers, which happens while it is read, and with variables, which happens in a class made for
 * it.
 */
class ExpressionTest {
	/** Names of inputs with a value that is easy to tell apart. */
	@BeforeEach
	void set() {
		EntityMoment.set(null, 2, 3, 5, -7, 0.5f, 0);
		EntityMoment.rule = 0;
		EntityMoment.frame = 0;
	}

	@ParameterizedTest
	@CsvSource(
			delimiter = ';',
			value = {
				"A + B * C ; 17", "(A + B) * C ; 25", "C - B - A ; 0", "D / B / A ; -1.16666", "-A * B ; -6", "- (A - B) ; 1", "A - -B ; 5",
				"+A ; 2", "C % B ; 2", "D % B ; -1", "fmod(D, B) ; 2", "fmod(C, B) ; 2", "D / 0 ; 0", "0 / (A - 2) ; 0", "sqrt(D) ; 0",
				"log(A - 2) ; 0", "A < B && B < C ; 1", "A > B || B > C ; 0", "A == 2 && !(B == 4) ; 1", "A != 2 || B <= 3 ; 1",
				"A >= 2 ; 1", "A < B == true ; 1", "!(A < B) ; 0", "1 + 2 == 3 ; 1", "true || false && false ; 1", "A < B || D / 0 > 1 ; 1",
				"sin(A) ; 0.9092974", "cos(A) ; -0.4161468", "tan(A) ; -2.185040", "asin(E) ; 0.5235988", "acos(E) ; 1.0471976",
				"atan(A) ; 1.1071487", "atan2(A, D) ; 2.8632930", "asin(A) ; 1.5707963", "torad(A * 90) ; 3.1415927", "todeg(pi / A) ; 90",
				"min(C, A, B) ; 2", "max(A, C, B) ; 5", "min(D) ; -7", "clamp(D, A, B) ; 2", "clamp(C, A, B) ; 3", "clamp(E, 0, 1) ; 0.5",
				"abs(D) ; 7", "floor(-E) ; -1", "ceil(E) ; 1", "exp(A) ; 7.389056", "frac(E + A) ; 0.5", "frac(-E / 2) ; 0.75",
				"log(C) ; 1.6094379", "pow(A, B) ; 8", "pow(A, 2) ; 4", "pow(A, 0.5) ; 1.4142135", "round(E) ; 1", "round(-E) ; 0",
				"round(-E - 0.1) ; -1", "signum(D) ; -1", "signum(A - 2) ; 0", "sqrt(A) ; 1.4142135", "lerp(E, A, B) ; 2.5",
				"if(A > B, 1, B > C, 2, 3) ; 3", "if(A < B, 1, B > C, 2, 3) ; 1", "if(A > B, 1, B < C, 2, 3) ; 2",
				"if(ifb(A < B, B < C, false), 4, 6) ; 4", "if(A > B, 1, 0) + if(A < B, 2, 0) ; 2", "between(B, A, C) ; 1",
				"between(D, A, C) ; 0", "equals(A, 2.05, 0.1) ; 1", "equals(A, B, 0.1) ; 0", "in(A, 1, 2, 3) ; 1", "in(A, 1, 3) ; 0",
				"in(D, 1, 3, -7) ; 1", "print(1, 1000, A) ; 2", "printb(1, 1000, A < B) ; 1", "1.5e1 + .5 ; 15.5",
				"2*(A+1)*(A+1)-(A+1) ; 15"})
	void givesWhatTheDocumentationSays(String expression, float expected) {
		var inputs = new String[][] {{"A", "limb_swing", "2"}, {"B", "limb_speed", "3"}, {"C", "age", "5"}, {"D", "head_yaw", "-7"},
			{"E", "head_pitch", "0.5"}};
		var alive = expression;
		var fixed = expression;
		for (var input : inputs) {
			alive = alive.replaceAll("\\b" + input[0] + "\\b", input[1]);
			fixed = fixed.replaceAll("\\b" + input[0] + "\\b", "(" + input[2] + ")");
		}
		assertEquals(expected, Toy.eval(alive), 1e-4f, alive);
		assertEquals(expected, Toy.eval(fixed), 1e-4f, fixed);
	}

	@ParameterizedTest
	@ValueSource(
			strings = {"", "1 +", "(1", "1)", "foo", "foo(1)", "sin()", "sin(1, 2)", "if(true, 1)", "if(true)", "1 2", "head.foo",
				"nobody.rx", "1..2", "a b", "min()", "\\", "head.rx = 1"})
	void nonsenseIsNamed(String expression) {
		var terms = new Terms();
		assertThrows(Broken.class, () -> Grammar.read(expression, terms, name -> null));
	}

	@Test
	void endlessNestingIsNoCrash() {
		assertThrows(Broken.class, () -> Grammar.read("(".repeat(100000), new Terms(), name -> null));
		assertThrows(Broken.class, () -> Grammar.read("-".repeat(100000) + "1", new Terms(), name -> null));
	}

	@Test
	void waveIsRightEverywhere() {
		for (double x = -50; x < 50; x += 0.01) {
			assertEquals(Math.sin(x), Functions.sin(x), 1e-8);
			assertEquals(Math.cos(x), Functions.cos(x), 1e-8);
		}
		assertEquals(Math.sin(1e6), Functions.sin(1e6), 1e-6);
	}

	@Test
	void chanceStaysTheSameForASeed() {
		var seen = new HashSet<Double>();
		double sum = 0;
		for (int i = 0; i < 1000; i++) {
			double value = Functions.random(i);
			assertTrue(value >= 0 && value < 1);
			assertEquals(value, Functions.random(i));
			seen.add(value);
			sum += value;
		}
		assertEquals(1000, seen.size());
		assertEquals(500, sum, 50);
		assertNotEquals(Toy.eval("random()"), Toy.eval("random()"));
	}

	@Test
	void sameTermsAreOne() {
		var terms = new Terms();
		var age = Grammar.read("sin(1 + 2) * 0 + 4", terms, name -> null);
		assertTrue(age.is(4));
		var inputs = new Program((name, channel, from) -> null);
		inputs.add("var.a", "sin(age) * 2 + limb_swing", null);
		inputs.add("var.b", "limb_swing + 2 * sin(age)", null);
		var steps = inputs.steps;
		assertEquals(steps.get(0).term(), steps.get(1).term());
	}
}
