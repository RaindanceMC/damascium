package de.raindancer118.damascium.models;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.ByteTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import sun.misc.Unsafe;

/** Which model an entity gets. */
class RulesTest {
	private static Unsafe unsafe;

	@BeforeAll
	static void start() throws ReflectiveOperationException {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		var field = Unsafe.class.getDeclaredField("theUnsafe");
		field.setAccessible(true);
		unsafe = (Unsafe) field.get(null);
	}

	/** An entity without a world. */
	private static Entity entity(long seed) {
		try {
			var entity = (Entity) unsafe.allocateInstance(ArmorStand.class);
			entity.setUUID(new UUID(seed, seed * 31));
			return entity;
		} catch (InstantiationException impossible) {
			throw new IllegalStateException(impossible);
		}
	}

	private static int[] count(Rules rules) {
		var count = new int[10];
		for (int i = 0; i < 3000; i++) {
			var memory = new Memory(new Slots(), new BlockPos(0, i % 100, 0));
			rules.choose(entity(i), memory);
			count[memory.model]++;
		}
		return count;
	}

	@Test
	void withoutAFileAllAreEquallyLikely() {
		var count = count(Rules.any(new int[] {1, 2, 5}));
		assertEquals(1000, count[1], 120);
		assertEquals(1000, count[2], 120);
		assertEquals(1000, count[5], 120);
	}

	@Test
	void weightsMakeSomeRare() {
		var count = count(Rules.read("models.1=2-3 4\nweights.1=80 15 5"));
		assertEquals(2400, count[2], 150);
		assertEquals(450, count[3], 100);
		assertEquals(150, count[4], 60);
	}

	@Test
	void anEntityKeepsItsModel() {
		var rules = Rules.any(new int[] {1, 2, 3, 4});
		var entity = entity(7);
		var first = new Memory(new Slots(), BlockPos.ZERO);
		var second = new Memory(new Slots(), BlockPos.ZERO);
		rules.choose(entity, first);
		rules.choose(entity, second);
		assertEquals(first.model, second.model);
	}

	@Test
	void theFirstRuleThatFitsCounts() {
		var rules = Rules.read("models.2=3\nheights.2=20-60\nskins.1=2\nmaxHeight.1=9\n");
		var memory = new Memory(new Slots(), new BlockPos(0, 5, 0));
		rules.choose(entity(1), memory);
		assertEquals(2, memory.model);
		assertEquals(1, memory.rule);
		memory = new Memory(new Slots(), new BlockPos(0, 30, 0));
		rules.choose(entity(1), memory);
		assertEquals(3, memory.model);
		assertEquals(2, memory.rule);
		memory = new Memory(new Slots(), new BlockPos(0, 99, 0));
		rules.choose(entity(1), memory);
		assertEquals(1, memory.model, "Whoever fits nowhere has the first one");
		assertEquals(0, memory.rule);
	}

	@Test
	void rangesMayBeBelowZero() {
		var range = Patterns.ranges("1-3 6 (-10)-(-5)");
		for (int i : new int[] {1, 3, 6, -10, -5}) {
			assertTrue(range.test(i));
		}
		for (int i : new int[] {0, 4, 5, 7, -4, -11}) {
			assertFalse(range.test(i));
		}
		assertThrows(Broken.class, () -> Patterns.ranges("some"));
	}

	@Test
	void textsAreRecognized() {
		assertTrue(Patterns.text("Alex").test("Alex"));
		assertFalse(Patterns.text("Alex").test("alex"));
		assertTrue(Patterns.text("ipattern:*let?er*").test("My LETTER."));
		assertTrue(Patterns.text("pattern:a.b*").test("a.bc"));
		assertFalse(Patterns.text("pattern:a.b*").test("axbc"));
		assertTrue(Patterns.text("regex:[0-9]+").test("12"));
		assertTrue(Patterns.text("!regex:[0-9]+").test("a"));
		assertTrue(Patterns.text("iregex:ab?").test("A"));
	}

	@Test
	void savedValuesAreCompared() {
		assertTrue(NbtCondition.matches(IntTag.valueOf(3), "3"));
		assertTrue(NbtCondition.matches(StringTag.valueOf("Alex"), "Alex"));
		assertTrue(NbtCondition.matches(ByteTag.valueOf(true), "raw:1b"));
		assertTrue(NbtCondition.matches(ByteTag.valueOf(false), "0"));
		assertTrue(NbtCondition.matches(null, "exists:false"));
		assertTrue(NbtCondition.matches(IntTag.valueOf(3), "exists:true"));
		assertFalse(NbtCondition.matches(null, "3"));
		assertTrue(NbtCondition.matches(null, "!3"));
	}

	@Test
	void nonsenseIsNamed() {
		assertThrows(Broken.class, () -> Rules.read("models.1=a"));
		assertThrows(Broken.class, () -> Rules.read("models.1=1\nheights.1=b"));
		assertThrows(Broken.class, () -> Rules.read("models.1=1\nname.1=regex:("));
	}
}
