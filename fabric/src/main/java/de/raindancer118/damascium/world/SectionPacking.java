package de.raindancer118.damascium.world;

import java.util.Arrays;
import java.util.function.IntUnaryOperator;
import net.minecraft.util.BitStorage;
import net.minecraft.util.ZeroBitStorage;
import net.minecraft.world.level.chunk.Palette;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.SingleValuePalette;

/**
 * What the server does with the 4096 blocks of each section whenever a chunk is read or saved. If somebody flies fast, that takes a quarter
 * of its time. Theorem 10 of docs/proof/world.md. Lithium (LGPL-3.0, CaffeineMC) makes both faster, too.
 */
public final class SectionPacking {
	/** Larger numbers belong to the global palette. */
	private static final int MAX_PALETTE_SIZE = 256;

	private SectionPacking() {}

	/**
	 * Replaces every number by its new one, and asks only once for each.
	 *
	 * @param newNumber always has the same answer for the same number
	 */
	public static void renumber(int[] numbers, IntUnaryOperator newNumber) {
		// One more than the new number, zero if it is not known yet
		var known = new int[MAX_PALETTE_SIZE];
		int lastOld = -1, lastNew = -1;
		for (int i = 0; i < numbers.length; i++) {
			int number = numbers[i];
			if (number != lastOld) {
				lastOld = number;
				if (number < 0 || number >= MAX_PALETTE_SIZE) {
					lastNew = newNumber.applyAsInt(number);
				} else if (known[number] == 0) {
					lastNew = newNumber.applyAsInt(number);
					known[number] = lastNew + 1;
				} else {
					lastNew = known[number] - 1;
				}
			}
			numbers[i] = lastNew;
		}
	}

	/**
	 * Fills the storage of {@code to} with the values of another one, and gives them their numbers in the same order as Minecraft:
	 * whichever comes first in the storage.
	 */
	public static <T> void copy(Palette<T> palette, BitStorage storage, PalettedContainer.Data<T> to) {
		if (storage instanceof ZeroBitStorage) {
			int number = to.palette().idFor(palette.valueFor(0));
			if (number == 0) {
				Arrays.fill(to.storage().getRaw(), 0);
				return;
			}
		}
		var numbers = new int[storage.getSize()];
		storage.unpack(numbers);
		renumber(numbers, number -> to.palette().idFor(palette.valueFor(number)));
		for (int i = 0; i < numbers.length; i++) {
			to.storage().set(i, numbers[i]);
		}
	}

	/** @return the value of all places in the container, or null if there may be more than one */
	public static <T> T singleValue(PalettedContainer<T> container) {
		return container.data.palette() instanceof SingleValuePalette<T> palette ? palette.value : null;
	}

	/** Like {@link PalettedContainer#count}, but in the order of the palette. */
	public static <T> void count(PalettedContainer<T> container, PalettedContainer.CountConsumer<T> consumer) {
		var palette = container.data.palette();
		var storage = container.data.storage();
		int size = palette.getSize();
		if (size == 1 || storage.getBits() > 8) {
			container.count(consumer);
			return;
		}
		var counts = new int[1 << storage.getBits()];
		storage.getAll(index -> counts[index]++);
		for (int i = 0; i < counts.length; i++) {
			if (counts[i] != 0) {
				consumer.accept(palette.valueFor(i), counts[i]);
			}
		}
	}
}
