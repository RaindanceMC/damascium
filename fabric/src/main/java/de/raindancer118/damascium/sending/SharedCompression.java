package de.raindancer118.damascium.sending;

import de.raindancer118.damascium.ForeignMixins;
import io.netty.buffer.ByteBuf;
import java.util.Arrays;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.LongAdder;
import net.minecraft.network.CompressionEncoder;

/**
 * Compresses large packets only once, no matter how many players get them. Most of them are chunks, and players who are close to each other
 * get the same ones. The first connection compresses, the others wait for the result for a few milliseconds. Theorem 2 of
 * docs/proof/sending.md.
 */
public final class SharedCompression {
	/** A packet and what it becomes. */
	private static final class Entry {
		private final byte[] packet;
		private final int hash;
		private final long createdNanos = System.nanoTime();
		private final CountDownLatch done = new CountDownLatch(1);
		/** Null until it is done, and afterwards if that has failed. */
		private byte[] compressed;

		Entry(byte[] packet) {
			this.packet = packet;
			hash = Arrays.hashCode(packet);
		}

		void finish(byte[] result) {
			compressed = result;
			done.countDown();
		}

		/** @return null if whoever began has not finished in time, or has failed */
		byte[] await() {
			try {
				return done.await(MAX_WAIT_MILLIS, TimeUnit.MILLISECONDS) ? compressed : null;
			} catch (InterruptedException stopped) {
				Thread.currentThread().interrupt();
				return null;
			}
		}

		long size() {
			return packet.length + compressed.length;
		}

		@Override
		public int hashCode() {
			return hash;
		}

		@Override
		public boolean equals(Object other) {
			return this == other || other instanceof Entry entry && hash == entry.hash && Arrays.equals(packet, entry.packet);
		}
	}

	/** Smaller packets are compressed before somebody else could have done it. */
	public static final int MIN_BYTES = 1024;
	static final long MAX_CACHED_BYTES = Math.min(32 << 20, Runtime.getRuntime().maxMemory() / 128);
	private static final long MAX_AGE_NANOS = TimeUnit.SECONDS.toNanos(30);
	private static final long MAX_WAIT_MILLIS = 5;
	/** How long after the last change of the connection there still seem to be several. */
	private static final long SEVERAL_FOR_NANOS = TimeUnit.SECONDS.toNanos(10);
	private static final boolean IS_UNCHANGED = !ForeignMixins.isChanged(CompressionEncoder.class, "encode");

	private static final ConcurrentHashMap<Entry, Entry> ENTRIES = new ConcurrentHashMap<>();
	private static final ConcurrentLinkedQueue<Entry> BY_AGE = new ConcurrentLinkedQueue<>();
	private static final AtomicLong CACHED_BYTES = new AtomicLong();
	private static final LongAdder HITS = new LongAdder();
	/** The identity hash of the encoder that had the last large packet, or 0. */
	private static volatile int lastEncoder;
	private static volatile boolean hasSeveral;
	private static volatile long lastSwitchNanos;

	private SharedCompression() {}

	/** @param compress reads the packet and writes the result, for the case that nobody knows it yet */
	public static void write(Object encoder, ByteBuf packet, ByteBuf out, Runnable compress) {
		if (!IS_UNCHANGED || !hasSeveralReceivers(encoder)) {
			compress.run();
			return;
		}
		var bytes = new byte[packet.readableBytes()];
		packet.getBytes(packet.readerIndex(), bytes);
		var entry = new Entry(bytes);
		var known = ENTRIES.putIfAbsent(entry, entry);
		if (known == null) {
			compressAndCache(entry, out, compress);
			return;
		}
		var compressed = known.await();
		if (compressed == null) {
			compress.run();
			return;
		}
		HITS.increment();
		packet.skipBytes(bytes.length);
		out.writeBytes(compressed);
	}

	private static void compressAndCache(Entry entry, ByteBuf out, Runnable compress) {
		int start = out.writerIndex();
		byte[] compressed = null;
		try {
			compress.run();
			compressed = new byte[out.writerIndex() - start];
			out.getBytes(start, compressed);
		} finally {
			// Whatever happens, nobody may wait for it any longer
			entry.finish(compressed);
			if (compressed == null) {
				ENTRIES.remove(entry);
			}
		}
		CACHED_BYTES.addAndGet(entry.size());
		BY_AGE.add(entry);
		long now = System.nanoTime();
		for (var oldest = BY_AGE.peek(); oldest != null
				&& (CACHED_BYTES.get() > MAX_CACHED_BYTES || now - oldest.createdNanos > MAX_AGE_NANOS); oldest = BY_AGE.peek()) {
			dropOldest();
		}
	}

	/** @return whether there was one */
	private static boolean dropOldest() {
		var oldest = BY_AGE.poll();
		if (oldest == null) {
			return false;
		}
		ENTRIES.remove(oldest);
		CACHED_BYTES.addAndGet(-oldest.size());
		return true;
	}

	private static void dropAll() {
		boolean hasMore = true;
		while (hasMore) {
			hasMore = dropOldest();
		}
	}

	/** Notes who gets this packet. With a single player, nobody would ever ask for the same one again. */
	private static boolean hasSeveralReceivers(Object encoder) {
		int current = System.identityHashCode(encoder);
		int previous = lastEncoder;
		if (current != previous) {
			lastEncoder = current;
			if (previous != 0) {
				lastSwitchNanos = System.nanoTime();
				hasSeveral = true;
			}
		} else if (hasSeveral && System.nanoTime() - lastSwitchNanos > SEVERAL_FOR_NANOS) {
			hasSeveral = false;
			dropAll();
		}
		return hasSeveral;
	}

	/** @return how many packets did not have to be compressed */
	static long hits() {
		return HITS.sum();
	}

	static long cachedBytes() {
		return CACHED_BYTES.get();
	}

	/** Starts from the beginning, for tests. */
	static void clear() {
		dropAll();
		HITS.reset();
		lastEncoder = 0;
		hasSeveral = false;
	}
}
