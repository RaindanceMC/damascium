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
 * Compresses large packets once, no matter how many players get them. Chunks mostly: players who are close to each other see the same ones.
 * docs/proof/sending.md, theorem 2.
 */
public final class SharedCompression {
	/** Smaller ones are compressed before somebody else could have done it. */
	public static final int LEAST = 1024;
	/** In bytes. */
	static final long MOST = Math.min(32 << 20, Runtime.getRuntime().maxMemory() / 128);
	private static final long TOGETHER = TimeUnit.SECONDS.toNanos(10);
	private static final long OLD = TimeUnit.SECONDS.toNanos(30);
	private static final long PATIENCE = 5;
	private static final boolean MINECRAFTS = !ForeignMixins.isChanged(CompressionEncoder.class, "encode");

	private static final ConcurrentHashMap<Packed, Packed> KNOWN = new ConcurrentHashMap<>();
	private static final ConcurrentLinkedQueue<Packed> AGE = new ConcurrentLinkedQueue<>();
	private static final AtomicLong SIZE = new AtomicLong();
	private static final LongAdder HITS = new LongAdder();
	private static volatile int last;
	private static volatile boolean areSeveral;
	private static volatile long severalAt;

	private SharedCompression() {
	}

	/** A packet and what it becomes. */
	private static final class Packed {
		final byte[] from;
		final int hash;
		final long born = System.nanoTime();
		private final CountDownLatch done = new CountDownLatch(1);
		private byte[] to;

		Packed(byte[] from) {
			this.from = from;
			hash = Arrays.hashCode(from);
		}

		void finish(byte[] result) {
			to = result;
			done.countDown();
		}

		/** @return null if whoever began has not finished in time, or failed */
		byte[] await() {
			try {
				return done.await(PATIENCE, TimeUnit.MILLISECONDS) ? to : null;
			} catch (InterruptedException stopped) {
				Thread.currentThread().interrupt();
				return null;
			}
		}

		long size() {
			return from.length + to.length;
		}

		@Override
		public int hashCode() {
			return hash;
		}

		@Override
		public boolean equals(Object other) {
			return this == other || other instanceof Packed packed && hash == packed.hash && Arrays.equals(from, packed.from);
		}
	}

	/** @param compress reads the packet and writes what it becomes, if nobody knows that yet */
	public static void write(Object encoder, ByteBuf packet, ByteBuf out, Runnable compress) {
		if (!MINECRAFTS || !isWorthIt(encoder)) {
			compress.run();
			return;
		}
		var from = new byte[packet.readableBytes()];
		packet.getBytes(packet.readerIndex(), from);
		var own = new Packed(from);
		var known = KNOWN.putIfAbsent(own, own);
		if (known == null) {
			remember(own, out, compress);
			return;
		}
		var to = known.await();
		if (to == null) {
			compress.run();
			return;
		}
		HITS.increment();
		packet.skipBytes(from.length);
		out.writeBytes(to);
	}

	private static void remember(Packed own, ByteBuf out, Runnable compress) {
		int start = out.writerIndex();
		byte[] to = null;
		try {
			compress.run();
			to = new byte[out.writerIndex() - start];
			out.getBytes(start, to);
		} finally {
			own.finish(to);
			if (to == null) {
				KNOWN.remove(own);
			}
		}
		SIZE.addAndGet(own.size());
		AGE.add(own);
		long now = System.nanoTime();
		for (var oldest = AGE.peek(); oldest != null && (SIZE.get() > MOST || now - oldest.born > OLD); oldest = AGE.peek()) {
			dropOldest();
		}
	}

	private static boolean dropOldest() {
		var oldest = AGE.poll();
		if (oldest == null) {
			return false;
		}
		KNOWN.remove(oldest);
		SIZE.addAndGet(-oldest.size());
		return true;
	}

	/** Only if several connections got large packets lately. */
	private static boolean isWorthIt(Object encoder) {
		int number = System.identityHashCode(encoder);
		int before = last;
		if (number != before) {
			last = number;
			if (before != 0) {
				severalAt = System.nanoTime();
				areSeveral = true;
			}
		} else if (areSeveral && System.nanoTime() - severalAt > TOGETHER) {
			areSeveral = false;
			while (dropOldest()) {
			}
		}
		return areSeveral;
	}

	static long hits() {
		return HITS.sum();
	}

	static long size() {
		return SIZE.get();
	}

	/** As if nobody had ever sent anything. */
	static void forget() {
		while (dropOldest()) {
		}
		HITS.reset();
		last = 0;
		areSeveral = false;
	}
}
