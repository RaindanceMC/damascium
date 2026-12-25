package de.raindancer118.damascium.ground;

import de.raindancer118.damascium.ForeignMixins;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import net.minecraft.world.level.levelgen.Beardifier;

/**
 * Around which places the structures near a chunk change its ground. {@link Beardifier} goes through all of their pieces for every single
 * block, and nearly everywhere the answer is 0. Theorem 14 of docs/proof/ground.md.
 */
public final class StructureReach {
	/** Implemented by {@link Beardifier}. */
	public interface Owner {
		StructureReach damascium$reach();
	}

	/** From this many blocks on, in any direction, nothing changes any more. */
	private static final int END = 12;
	private static final int EDGES = 6;
	/** For a {@link Beardifier} that another mod has taught something else. */
	private static final StructureReach EVERYWHERE = new StructureReach(new int[] {Integer.MIN_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE,
		Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MAX_VALUE});
	private static final boolean IS_UNCHANGED = !ForeignMixins.isIn(Beardifier.class);

	/** The lowest and highest x, y and z of each place. */
	private final int[] places;

	private StructureReach(int[] places) {
		this.places = places;
	}

	public static StructureReach of(Beardifier structures) {
		if (!IS_UNCHANGED) {
			return EVERYWHERE;
		}
		var places = new IntArrayList();
		var pieces = structures.pieceIterator;
		while (pieces.hasNext()) {
			var piece = pieces.next();
			var box = piece.box();
			int ground = box.minY() + piece.groundLevelDelta();
			add(places, box.minX(), box.maxX(), Math.min(box.minY(), ground), Math.max(box.maxY(), ground), box.minZ(), box.maxZ());
		}
		pieces.back(Integer.MAX_VALUE);
		var junctions = structures.junctionIterator;
		while (junctions.hasNext()) {
			var junction = junctions.next();
			int x = junction.getSourceX();
			int y = junction.getSourceGroundY();
			int z = junction.getSourceZ();
			add(places, x, x, y, y, z, z);
		}
		junctions.back(Integer.MAX_VALUE);
		return new StructureReach(places.toIntArray());
	}

	private static void add(IntArrayList places, int minX, int maxX, int minY, int maxY, int minZ, int maxZ) {
		places.add(minX - END);
		places.add(maxX + END);
		places.add(minY - END);
		places.add(maxY + END);
		places.add(minZ - END);
		places.add(maxZ + END);
	}

	/** @return false if the structures leave all of these blocks alone */
	public boolean touches(int minX, int minY, int minZ, int width, int height) {
		for (int i = 0; i < places.length; i += EDGES) {
			if (minX <= places[i + 1] && minX + width > places[i] && minY <= places[i + 3] && minY + height > places[i + 2]
					&& minZ <= places[i + 5] && minZ + width > places[i + 4]) {
				return true;
			}
		}
		return false;
	}
}
