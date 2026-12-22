package de.raindancer118.damascium.lod;

import com.google.common.collect.MapMaker;
import java.nio.ByteBuffer;
import java.util.Map;

/** A DH vertex buffer that knows its faces. */
public interface LodBuffer {
	/** Scanned on DH's worker threads, picked up when the render thread uploads the same buffer. Weak keys compare by identity. */
	Map<ByteBuffer, LodFaces> SCANNED = new MapMaker().weakKeys().makeMap();

	/** @return null if nothing has been uploaded yet */
	LodFaces damascium$faces();
}
