package de.raindancer118.damascium.batch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class DrawOrderTest {
	private record Draw(int thing, String type) {}

	/** Puts what was drawn into the batches like {@link Batches} does. */
	private static final class Drawing {
		final DrawOrder<String> order = new DrawOrder<>();
		final List<List<Draw>> batches = new ArrayList<>();
		int thing;

		void next() {
			order.next();
			thing++;
		}

		void draw(String type) {
			int batch = order.pick(type, blends(type), !type.startsWith("strip"));
			if (order.isNew()) {
				batches.add(batch, new ArrayList<>());
			}
			batches.get(batch).add(new Draw(thing, type));
		}

		Drawing thing(String... types) {
			next();
			for (var type : types) {
				draw(type);
			}
			return this;
		}

		String types() {
			for (int i = 0; i < batches.size(); i++) {
				var type = order.type(i);
				assertTrue(batches.get(i).stream().allMatch(draw -> draw.type.equals(type)));
			}
			assertEquals(batches.size(), order.size());
			return batches.stream().map(batch -> batch.getFirst().type).collect(Collectors.joining(" "));
		}
	}

	private static boolean blends(String type) {
		return type.startsWith("glass");
	}

	@Test
	void everythingThatHasToStayInOrderDoes() {
		var random = new Random(7);
		for (int world = 0; world < 1000; world++) {
			var drawing = new Drawing();
			var original = new ArrayList<Draw>();
			int types = 1 + random.nextInt(8);
			for (int thing = 0; thing < 60; thing++) {
				drawing.next();
				for (int i = random.nextInt(6); i >= 0; i--) {
					var type = switch (random.nextInt(8)) {
						case 0, 1 -> "glass";
						case 2 -> "strip";
						default -> "stone";
					} + random.nextInt(types);
					drawing.draw(type);
					original.add(new Draw(drawing.thing, type));
				}
			}
			drawing.types();
			var drawn = drawing.batches.stream().flatMap(List::stream).toList();
			assertEquals(original.size(), drawn.size());
			assertEquals(original.stream().filter(draw -> blends(draw.type)).toList(),
					drawn.stream().filter(draw -> blends(draw.type)).toList(), "something see-through changed places");
			for (int thing = 1; thing <= drawing.thing; thing++) {
				int at = thing;
				assertEquals(original.stream().filter(draw -> draw.thing == at).toList(),
						drawn.stream().filter(draw -> draw.thing == at).toList(), "layers of one thing changed places");
			}
		}
	}

	@Test
	void aHerdNeedsOneBatchPerTexture() {
		var drawing = new Drawing();
		for (int i = 0; i < 100; i++) {
			drawing.thing(i % 2 == 0 ? "cow" : "pig");
		}
		assertEquals(2, drawing.batches.size());
	}

	/** Rows of signs, banners and pots. As a single thing each of them would need draws of its own. */
	@Test
	void aStorageRoomNeedsOneBatchPerType() {
		var room = new Drawing();
		var single = new Drawing();
		single.next();
		for (var types : List.of(List.of("wood", "glass letters"), List.of("cloth", "glass pattern"), List.of("pot"))) {
			for (int i = 0; i < 64; i++) {
				room.thing(types.toArray(String[]::new));
				types.forEach(single::draw);
			}
		}
		assertEquals("pot cloth wood glass letters glass pattern", room.types());
		assertTrue(single.batches.size() > 200, "a single thing keeps its order");
	}

	@Test
	void differentClothesFindTheirPlaceInBetween() {
		assertEquals("villager snow desert farmer",
				new Drawing().thing("villager", "desert", "farmer").thing("villager", "snow", "farmer").types());
	}

	@Test
	void everySkinComesBeforeTheArmour() {
		var drawing = new Drawing();
		for (int i = 0; i < 100; i++) {
			drawing.thing("skin" + i, "boots", "helmet");
		}
		assertEquals(102, drawing.batches.size());
	}

	/** Solid things behind it have to be there already. */
	@Test
	void whatBlendsComesLate() {
		assertEquals("cow slime glass", new Drawing().thing("slime", "glass").thing("cow").types());
		assertEquals("cow slime glass1 glass2", new Drawing().thing("slime", "glass1").thing("cow", "glass2").types());
	}

	@Test
	void stripsAreNeverJoined() {
		assertEquals("strip strip", new Drawing().thing("strip", "strip").types());
	}

	@Test
	void clearStartsOver() {
		var order = new DrawOrder<String>();
		order.pick("cow", false, true);
		order.pick("glass", true, true);
		order.clear();
		assertEquals(0, order.size());
		assertEquals(0, order.pick("glass", true, true));
		assertTrue(order.isNew());
	}
}
