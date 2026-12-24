package de.raindancer118.damascium.sharing;

import java.util.Arrays;
import net.minecraft.world.level.chunk.DataLayer;

/**
 * The light of a section, whose bytes may belong to other layers as well, until one of them writes and makes its own copy first.
 * Implemented by {@code DataLayer}. Theorem 4 of docs/proof/sharing.md.
 */
public interface SharedLight {
	/** For each brightness the bytes of a section that has it everywhere. Nobody may write into these. */
	byte[][] UNIFORM = createUniform();

	/** @return only to read */
	byte[] damascium$bytes();

	/**
	 * Uses the bytes of another layer if they are equal to the own ones. Only for the thread that writes into this layer.
	 *
	 * @param bytes that the other layer never writes into from now on
	 */
	void damascium$adoptIfEqual(byte[] bytes);

	/** Tells the layer that its bytes belong to somebody else as well. */
	void damascium$markShared(byte[] bytes);

	private static byte[][] createUniform() {
		var layers = new byte[16][DataLayer.SIZE];
		for (int light = 0; light < layers.length; light++) {
			Arrays.fill(layers[light], (byte) (light | light << 4));
		}
		return layers;
	}

	/** @return only to read, unlike {@link DataLayer#getData}. Later changes of the layer do not show. */
	static byte[] read(DataLayer layer) {
		return layer instanceof SharedLight light ? light.damascium$bytes() : layer.getData();
	}

	/** @param bytes that somebody else may have too */
	static DataLayer createLayer(byte[] bytes) {
		if (Arrays.equals(bytes, UNIFORM[15])) {
			return new DataLayer(15);
		}
		var layer = new DataLayer(bytes);
		((SharedLight) layer).damascium$markShared(bytes);
		return layer;
	}
}
