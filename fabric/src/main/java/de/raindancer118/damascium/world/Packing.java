package de.raindancer118.damascium.world;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.IntUnaryOperator;
import net.minecraft.core.IdMap;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.PalettedContainerRO;
import net.minecraft.world.level.chunk.SingleValuePalette;

/**
 * What the server does with the 4096 blocks of each section whenever a chunk is read or saved, and that is a quarter of its time if
 * somebody flies fast. See docs/proof/world.md, theorem 10. Lithium (LGPL-3.0, CaffeineMC) makes both faster, too.
 */
public final class Packing {
	/** Larger numbers are those of the whole game. */
	private static final int LARGEST = 256;

	private Packing() {
	}

	/** Gives every number a new one, and asks only once for each. */
	public static void renumber(int[] numbers, IntUnaryOperator renumbering) {
		var known = new int[LARGEST];
		int last = -1, now = -1;
		for (int i = 0; i < numbers.length; i++) {
			int number = numbers[i];
			if (number != last) {
				last = number;
				if (number < 0 || number >= LARGEST) {
					now = renumbering.applyAsInt(number);
				} else if (known[number] == 0) {
					now = renumbering.applyAsInt(number);
					known[number] = now + 1;
				} else {
					now = known[number] - 1;
				}
			}
			numbers[i] = now;
		}
	}

	/** @return null if there is more than one kind of thing in there */
	public static <T> PalettedContainerRO.PackedData<T> packSingle(PalettedContainer<T> container, IdMap<T> ids, PalettedContainer.Strategy strategy) {
		if (container.data.palette() instanceof SingleValuePalette<T> palette && palette.value != null && strategy.calculateBitsForSerialization(ids, 1) == 0) {
			return new PalettedContainerRO.PackedData<>(new ArrayList<>(List.of(palette.value)), Optional.empty());
		}
		return null;
	}

	/** Like {@link PalettedContainer#count}, but not in the same order. */
	public static <T> void count(PalettedContainer<T> container, PalettedContainer.CountConsumer<T> counts) {
		var palette = container.data.palette();
		var storage = container.data.storage();
		int size = palette.getSize();
		if (size == 1 || storage.getBits() > 8) {
			container.count(counts);
			return;
		}
		var found = new int[1 << storage.getBits()];
		storage.getAll(number -> found[number]++);
		for (int i = 0; i < found.length; i++) {
			if (found[i] != 0) {
				counts.accept(palette.valueFor(i), found[i]);
			}
		}
	}
}
