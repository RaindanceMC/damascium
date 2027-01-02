package de.raindancer118.damascium.sending;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;
import io.papermc.crumple.Crumple;
import io.papermc.crumple.CrumpleOptions;
import io.papermc.crumple.compression.CrumpleCompressor;
import io.papermc.crumple.compression.CrumpleCompressorFactory;
import io.papermc.paper.network.ConnectionEvent;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Random;
import net.minecraft.network.CompressionEncoder;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Whoever gets a packet, gets what Paper would have sent. */
class SharedEncoderTest {
	private static final int THRESHOLD = 256;

	@TempDir
	static Path folder;

	@BeforeAll
	static void load() {
		Crumple.load(CrumpleOptions.defaults().withTemporaryDirectory(folder));
	}

	@AfterEach
	void forget() {
		SharedCompression.clear();
	}

	private static CrumpleCompressor compressor() {
		return ((CrumpleCompressorFactory) Crumple.compress().factory()).create(-1);
	}

	private static EmbeddedChannel connection() {
		var channel = new EmbeddedChannel();
		channel.pipeline().addLast("compress", new CompressionEncoder(compressor(), THRESHOLD));
		SharedEncoder.watch(channel, SharedEncoderTest::compressor);
		channel.pipeline().fireUserEventTriggered(ConnectionEvent.COMPRESSION_THRESHOLD_SET);
		return channel;
	}

	private static byte[] send(EmbeddedChannel channel, byte[] packet) {
		channel.writeOutbound(Unpooled.directBuffer().writeBytes(packet));
		ByteBuf sent = channel.readOutbound();
		var bytes = new byte[sent.readableBytes()];
		sent.readBytes(bytes);
		sent.release();
		return bytes;
	}

	private static byte[] packet(Random random) {
		var packet = new byte[random.nextInt(3) == 0 ? random.nextInt(2000) : random.nextInt(90_000)];
		for (int i = 0, last = 0; i < packet.length; i++) {
			last = random.nextInt(5) == 0 ? random.nextInt(40) : last;
			packet[i] = (byte) last;
		}
		return packet;
	}

	@Test
	void everybodyGetsTheBytesOfPaper() {
		var random = new Random(12);
		var plain = new EmbeddedChannel(new CompressionEncoder(compressor(), THRESHOLD));
		var players = new ArrayList<EmbeddedChannel>();
		for (int i = 0; i < 4; i++) {
			players.add(connection());
		}
		for (int i = 0; i < 200; i++) {
			var packet = packet(random);
			var expected = send(plain, packet);
			for (var player : players) {
				assertArrayEquals(expected, send(player, packet));
			}
		}
		assertTrue(SharedCompression.hits() > 300, SharedCompression.hits() + " were shared");
	}

	@Test
	void theThresholdStays() {
		var channel = connection();
		var encoder = (SharedEncoder) channel.pipeline().get("compress");
		assertEquals(THRESHOLD, encoder.getThreshold());
		// A second time, Paper only tells the encoder
		channel.pipeline().fireUserEventTriggered(ConnectionEvent.COMPRESSION_THRESHOLD_SET);
		assertSame(encoder, channel.pipeline().get("compress"));
	}

	/** Another plugin may have put its own there. */
	@Test
	void leavesOthersAlone() {
		var channel = new EmbeddedChannel();
		var other = new CompressionEncoder(THRESHOLD) {};
		channel.pipeline().addLast("compress", other);
		SharedEncoder.watch(channel, SharedEncoderTest::compressor);
		channel.pipeline().fireUserEventTriggered(ConnectionEvent.COMPRESSION_THRESHOLD_SET);
		assertSame(other, channel.pipeline().get("compress"));
	}
}
