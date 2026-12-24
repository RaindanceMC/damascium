package de.raindancer118.damascium.world;

import java.lang.invoke.VarHandle;
import java.util.Collection;
import net.minecraft.tags.TagKey;

/**
 * Tags as numbers, so that "is this block in that tag" is one bit instead of a search through a set that computes the hash of a
 * name every time. See docs/proof/world.md, theorem 7.
 */
public final class TagBits {
	public interface Numbered {
		/** Zero if it has none. */
		int damascium$number();

		void damascium$number(int number);
	}

	/** Mods may invent tags without end. Whatever comes later has no number. */
	private static final int MOST = 1 << 13;
	private static int last;

	private TagBits() {
	}

	/** Only for the one object that Minecraft keeps per tag. */
	public static synchronized void count(Numbered tag) {
		if (tag.damascium$number() == 0 && last < MOST) {
			tag.damascium$number(++last);
		}
	}

	public static long[] of(Collection<? extends TagKey<?>> tags) {
		return of(tags.stream().mapToInt(TagBits::number).toArray());
	}

	/** @return null if one of them has no number */
	static long[] of(int[] numbers) {
		int most = 0;
		for (int number : numbers) {
			if (number == 0) {
				return null;
			}
			most = Math.max(most, number);
		}
		var marks = new long[(most >> 6) + 1];
		for (int number : numbers) {
			marks[number >> 6] |= 1L << number;
		}
		// Threads that build chunks ask while tags are loaded. Without this, some processors may show them the array before what is in it
		VarHandle.releaseFence();
		return marks;
	}

	public static int number(TagKey<?> tag) {
		return (Object) tag instanceof Numbered numbered ? numbered.damascium$number() : 0;
	}

	public static boolean contain(long[] marks, int number) {
		return number >> 6 < marks.length && (marks[number >> 6] >>> number & 1) != 0;
	}
}
