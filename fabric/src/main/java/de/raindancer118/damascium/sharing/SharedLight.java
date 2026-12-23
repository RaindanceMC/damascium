package de.raindancer118.damascium.sharing;

import java.util.Arrays;
import net.minecraft.world.level.chunk.DataLayer;

/** The light of a section, whose bytes may belong to others as well, until one of them writes. See docs/proof/sharing.md, theorem 4. */
public interface SharedLight {
	/** Nobody may write into these. */
	byte[][] EVEN = even();

	/** @return only to read */
	byte[] damascium$bytes();

	/**
	 * Only for the thread that writes into it.
	 *
	 * @param bytes that somebody else has noted already. The layer takes them if they are equal to its own
	 */
	void damascium$join(byte[] bytes);

	/** Notes that somebody else has the bytes too. */
	void damascium$note(byte[] bytes);

	private static byte[][] even() {
		var all = new byte[16][DataLayer.SIZE];
		for (int light = 0; light < all.length; light++) {
			Arrays.fill(all[light], (byte) (light | light << 4));
		}
		return all;
	}

	/** @return only to read, unlike {@link DataLayer#getData}. Later changes of the layer do not show. */
	static byte[] read(DataLayer layer) {
		return layer instanceof SharedLight light ? light.damascium$bytes() : layer.getData();
	}

	/** @param bytes that somebody else may have too */
	static DataLayer layer(byte[] bytes) {
		if (Arrays.equals(bytes, EVEN[15])) {
			return new DataLayer(15);
		}
		var layer = new DataLayer(bytes);
		((SharedLight) layer).damascium$note(bytes);
		return layer;
	}
}
