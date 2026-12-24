package de.raindancer118.damascium.shaders;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class ConditionTest {
	private final Warnings warnings = new Warnings();

	private long value(String expression) {
		return Condition.value(List.of(Lexer.tokens(expression)), warnings, "test");
	}

	/** An expression with every operator at random, written with as few parentheses as C allows, and its value. */
	private record Expression(String text, long value, int rank) {
		static Expression random(Random random, int depth) {
			if (depth == 0 || random.nextInt(6) == 0) {
				int number = random.nextInt(9);
				return new Expression(random.nextBoolean() ? "" + number : "0x" + number + "u", number, 12);
			}
			if (random.nextInt(8) == 0) {
				var a = random(random, depth - 1);
				boolean not = random.nextBoolean();
				return new Expression((not ? "!" : "- ") + a.in(11), not ? a.value == 0 ? 1 : 0 : -a.value, 11);
			}
			if (random.nextInt(10) == 0) {
				var a = random(random, depth - 1);
				var b = random(random, depth - 1);
				var c = random(random, depth - 1);
				return new Expression(a.in(1) + "?" + b.text + ":" + c.text, a.value != 0 ? b.value : c.value, 0);
			}
			String[] operators = {"||", "&&", "|", "^", "&", "==", "!=", "<", ">", "<=", ">=", "+", "-", "*", "/", "%"};
			int[] ranks = {1, 2, 3, 4, 5, 6, 6, 7, 7, 7, 7, 9, 9, 10, 10, 10};
			int i = random.nextInt(operators.length);
			var a = random(random, depth - 1);
			var b = random(random, depth - 1);
			if (i >= 14 && b.value == 0) {
				i = 13;
			}
			long value = switch (operators[i]) {
				case "||" -> a.value != 0 || b.value != 0 ? 1 : 0;
				case "&&" -> a.value != 0 && b.value != 0 ? 1 : 0;
				case "|" -> a.value | b.value;
				case "^" -> a.value ^ b.value;
				case "&" -> a.value & b.value;
				case "==" -> a.value == b.value ? 1 : 0;
				case "!=" -> a.value != b.value ? 1 : 0;
				case "<" -> a.value < b.value ? 1 : 0;
				case ">" -> a.value > b.value ? 1 : 0;
				case "<=" -> a.value <= b.value ? 1 : 0;
				case ">=" -> a.value >= b.value ? 1 : 0;
				case "+" -> a.value + b.value;
				case "-" -> a.value - b.value;
				case "*" -> a.value * b.value;
				case "/" -> a.value / b.value;
				default -> a.value % b.value;
			};
			return new Expression(a.in(ranks[i]) + " " + operators[i] + " " + b.in(ranks[i] + 1), value, ranks[i]);
		}

		String in(int rank) {
			return rank > this.rank ? "(" + text + ")" : text;
		}
	}

	@Test
	void randomExpressionsHaveTheValueOfC() {
		var random = new Random(1);
		for (int i = 0; i < 20_000; i++) {
			var expression = Expression.random(random, 5);
			assertEquals(expression.value, value(expression.text), expression.text);
		}
		assertTrue(warnings.all().isEmpty());
	}

	@Test
	void numbersInAllSpellings() {
		assertEquals(255, value("0xFF"));
		assertEquals(255, value("0xffu"));
		assertEquals(8, value("010"));
		assertEquals(2, value("2.75"));
		assertEquals(1, value("1.0f"));
		assertEquals(12101, value("12101"));
	}

	@Test
	void whatMakesNoSenseIsZeroAndWarns() {
		assertEquals(0, value(""));
		assertEquals(1, value("== 0"));
		assertEquals(0, value("5 / 0"));
		assertEquals(0, value("SOMETHING"));
		assertEquals(3, warnings.all().size());
		assertFalse(Condition.test(List.of(), warnings, "elsewhere"));
	}

	@Test
	void deepNestingIsAnErrorInsteadOfAFullStack() {
		assertThrows(PackException.class, () -> value("(".repeat(100_000)));
		assertThrows(PackException.class, () -> value("1 ? ".repeat(100_000)));
		assertEquals(1, value("!".repeat(100_000) + "1"));
	}
}
