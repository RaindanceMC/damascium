package de.raindancer118.damascium.sending;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Random;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;
import java.util.zip.Deflater;
import net.minecraft.network.CompressionEncoder;
import net.minecraft.network.VarInt;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SharedCompressionTest {
	private static final int THRESHOLD = 256;

	@BeforeEach
	void forget() {
		SharedCompression.clear();
	}

	/** Worked out without Minecraft. */
	private static byte[] expected(byte[] packet) {
		var out = Unpooled.buffer();
		if (packet.length < THRESHOLD) {
			VarInt.write(out, 0);
			out.writeBytes(packet);
		} else {
			VarInt.write(out, packet.length);
			var deflater = new Deflater();
			deflater.setInput(packet);
			deflater.finish();
			var part = new byte[1000];
			while (!deflater.finished()) {
				out.writeBytes(part, 0, deflater.deflate(part));
			}
			deflater.end();
		}
		return bytes(out);
	}

	private static byte[] bytes(ByteBuf from) {
		var bytes = new byte[from.readableBytes()];
		from.readBytes(bytes);
		from.release();
		return bytes;
	}

	private static byte[] sent(EmbeddedChannel channel, byte[] packet) {
		channel.writeOutbound(Unpooled.directBuffer().writeBytes(packet));
		return bytes(channel.readOutbound());
	}

	private static EmbeddedChannel connection() {
		return new EmbeddedChannel(new CompressionEncoder(THRESHOLD));
	}

	private static byte[] packet(Random random, int size) {
		var packet = new byte[size];
		for (int i = 0; i < size; i++) {
			packet[i] = (byte) random.nextInt(6);
		}
		return packet;
	}

	@Test
	void sameBytesForEverybody() {
		var random = new Random(118);
		var connections = IntStream.range(0, 5).mapToObj(i -> connection()).toList();
		for (int round = 0; round < 300; round++) {
			var packet = packet(random, random.nextInt(round % 10 == 0 ? 60_000 : 3000));
			var expected = expected(packet);
			for (var connection : connections) {
				assertArrayEquals(expected, sent(connection, packet));
			}
		}
		assertTrue(SharedCompression.hits() > 200, "nothing was remembered: " + SharedCompression.hits());
	}

	/** Same hash, other bytes: 31 * 'a' + 'a' is 31 * 'b' + 'B'. */
	@Test
	void doesNotTrustHashes() {
		var one = connection();
		var other = connection();
		var first = new byte[4096];
		var second = first.clone();
		first[100] = 'a';
		first[101] = 'a';
		second[100] = 'b';
		second[101] = 'B';
		assertEquals(Arrays.hashCode(first), Arrays.hashCode(second));
		sent(one, first);
		sent(other, first);
		assertArrayEquals(expected(second), sent(one, second));
		assertArrayEquals(expected(second), sent(other, second));
		assertArrayEquals(expected(first), sent(other, first));
	}

	@Test
	void oneConnectionRemembersNothing() {
		var connection = connection();
		var random = new Random(5);
		for (int i = 0; i < 50; i++) {
			sent(connection, packet(random, 5000));
		}
		assertEquals(0, SharedCompression.cachedBytes());
	}

	@Test
	void forgetsTheOldest() {
		var one = connection();
		var other = connection();
		var random = new Random(7);
		for (int i = 0; i < 400; i++) {
			// Mostly zeros, which are compressed fifty times as fast
			var packet = Arrays.copyOf(packet(random, 200), 200_000);
			assertArrayEquals(sent(one, packet), sent(other, packet));
			assertTrue(SharedCompression.cachedBytes() <= SharedCompression.MAX_CACHED_BYTES, SharedCompression.cachedBytes() + " bytes");
		}
		assertTrue(SharedCompression.cachedBytes() > SharedCompression.MAX_CACHED_BYTES / 2);
	}

	@Test
	void manyAtOnce() throws Exception {
		var random = new Random(9);
		var packets = IntStream.range(0, 100).mapToObj(i -> packet(random, 2000 + random.nextInt(20_000))).toList();
		long size = packets.stream().mapToLong(packet -> 2L * packet.length).sum();
		assertTrue(size < SharedCompression.MAX_CACHED_BYTES, "too many to remember all of them");
		var expected = packets.stream().map(SharedCompressionTest::expected).toList();
		var wrong = new AtomicInteger();
		try (var threads = Executors.newFixedThreadPool(8)) {
			var jobs = new ArrayList<Callable<Void>>();
			for (int thread = 0; thread < 8; thread++) {
				jobs.add(() -> {
					var connection = connection();
					for (int i = 0; i < packets.size(); i++) {
						if (!Arrays.equals(expected.get(i), sent(connection, packets.get(i)))) {
							wrong.incrementAndGet();
						}
					}
					return null;
				});
			}
			for (var job : threads.invokeAll(jobs)) {
				job.get();
			}
		}
		assertEquals(0, wrong.get());
		// How many of them had to wait too long depends on the computer, but whoever comes later finds everything
		long before = SharedCompression.hits();
		var late = connection();
		for (int i = 0; i < packets.size(); i++) {
			assertArrayEquals(expected.get(i), sent(late, packets.get(i)));
		}
		assertEquals(packets.size(), SharedCompression.hits() - before);
	}
}
