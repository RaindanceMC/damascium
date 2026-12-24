package de.raindancer118.damascium.engine;

/** When a chunk arrives, Minecraft tells every section of it and all 26 around each one, so most of them hear it nine times. */
public final class ChunkArrival {
	private ChunkArrival() {}

	/**
	 * Theorem 13 of docs/proof/start.md.
	 * @param index of the section in its chunk, which has this many.
	 * @return whether its neighbours have to hear of it from this one
	 */
	public static boolean isEnough(int index, int count) {
		return index % 3 == 0 || index == count - 1;
	}
}
