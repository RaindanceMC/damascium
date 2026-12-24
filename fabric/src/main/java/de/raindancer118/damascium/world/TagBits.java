package de.raindancer118.damascium.world;

import java.lang.invoke.VarHandle;
import java.util.Collection;
import net.minecraft.tags.TagKey;

/**
 * Gives tags a number, so that "is this block in that tag" becomes a look at one bit. Minecraft searches a set for the tag instead, which
 * computes the hash of its name every time. Theorem 7 of docs/proof/world.md.
 */
public final class TagBits {
	/** Implemented by {@code TagKey}. */
	public interface Numbered {
		/** @return zero if the tag has no number */
		int damascium$number();

		void damascium$setNumber(int number);
	}

	/** Mods may create tags without end. Later ones have no number and are looked up by name. */
	private static final int MAX_NUMBER = 1 << 13;
	private static int lastNumber;

	private TagBits() {}

	/** @param tag the one object that Minecraft keeps for this tag */
	public static synchronized void assignNumber(Numbered tag) {
		if (tag.damascium$number() == 0 && lastNumber < MAX_NUMBER) {
			tag.damascium$setNumber(++lastNumber);
		}
	}

	/** @return one bit for each of the tags by its number, or null if one of them has none */
	public static long[] of(Collection<? extends TagKey<?>> tags) {
		return of(tags.stream().mapToInt(TagBits::number).toArray());
	}

	static long[] of(int[] numbers) {
		int highest = 0;
		for (int number : numbers) {
			if (number == 0) {
				return null;
			}
			highest = Math.max(highest, number);
		}
		var bits = new long[(highest >> 6) + 1];
		for (int number : numbers) {
			bits[number >> 6] |= 1L << number;
		}
		// Other threads ask while tags are loaded. Without this, some processors may show them the array before its content
		VarHandle.releaseFence();
		return bits;
	}

	/** @return zero if the tag has no number */
	public static int number(TagKey<?> tag) {
		return (Object) tag instanceof Numbered numbered ? numbered.damascium$number() : 0;
	}

	public static boolean contains(long[] bits, int number) {
		return number >> 6 < bits.length && (bits[number >> 6] >>> number & 1) != 0;
	}
}
