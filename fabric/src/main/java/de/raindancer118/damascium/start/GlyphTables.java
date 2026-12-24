package de.raindancer118.damascium.start;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.ref.WeakReference;
import java.nio.ByteBuffer;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Reads the tables with the 60,000 letters of the Unicode font only once, and not again with every resource pack that has none of its own.
 * Theorem 12 of docs/proof/start.md.
 */
public final class GlyphTables {
	/** Makes a table out of a file. */
	public interface Reader<T> {
		T read(InputStream file) throws IOException;
	}

	/** @param hash of the file */
	private record Key(ByteBuffer hash, List<?> widths) {}

	/** Weak, because the fonts that draw with a table hold it themselves. */
	private static final Map<Key, WeakReference<Object>> TABLES = new ConcurrentHashMap<>();

	private GlyphTables() {}

	/** @param widths everything else that decides about the table */
	@SuppressWarnings("unchecked")
	public static <T> T read(InputStream file, List<?> widths, Reader<T> reader) throws IOException {
		var content = file.readAllBytes();
		var key = new Key(ByteBuffer.wrap(hash(content)), List.copyOf(widths));
		var known = TABLES.get(key);
		var table = known == null ? null : (T) known.get();
		if (table == null) {
			table = reader.read(new ByteArrayInputStream(content));
			TABLES.values().removeIf(any -> any.refersTo(null));
			TABLES.put(key, new WeakReference<>(table));
		}
		return table;
	}

	private static byte[] hash(byte[] content) {
		try {
			return MessageDigest.getInstance("SHA-256").digest(content);
		} catch (NoSuchAlgorithmException impossible) {
			throw new IllegalStateException(impossible);
		}
	}
}
