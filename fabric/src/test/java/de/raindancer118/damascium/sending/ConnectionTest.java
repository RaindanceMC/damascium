package de.raindancer118.damascium.sending;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.netty.bootstrap.Bootstrap;
import io.netty.bootstrap.ServerBootstrap;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.ChannelPromise;
import io.netty.channel.DefaultEventLoopGroup;
import io.netty.channel.local.LocalAddress;
import io.netty.channel.local.LocalChannel;
import io.netty.channel.local.LocalServerChannel;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.SharedConstants;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** A real connection with real event loops, only that nobody is at the other end. */
class ConnectionTest {
	private static final DefaultEventLoopGroup LOOPS = new DefaultEventLoopGroup(2);
	private static final Object FLUSH = "flush";

	@BeforeAll
	static void start() {
		SharedConstants.tryDetectVersion();
		net.minecraft.server.Bootstrap.bootStrap();
	}

	@AfterAll
	static void stop() {
		LOOPS.shutdownGracefully();
	}

	private record Line(Connection connection, Channel channel, List<Object> written) {
		/** @return the packets and flushes in the order in which they came, once everything until now is through */
		List<Object> settled() throws InterruptedException {
			channel.eventLoop().submit(() -> {}).sync();
			return List.copyOf(written);
		}
	}

	private static Line open(String name) throws InterruptedException {
		var address = new LocalAddress(name);
		new ServerBootstrap().group(LOOPS).channel(LocalServerChannel.class).childHandler(new ChannelInitializer<>() {
			@Override
			protected void initChannel(Channel channel) {}
		}).bind(address).sync();
		var written = Collections.synchronizedList(new ArrayList<>());
		var connection = new AtomicReference<Connection>();
		var channel = new Bootstrap().group(LOOPS).channel(LocalChannel.class).handler(new ChannelInitializer<>() {
			@Override
			protected void initChannel(Channel channel) {
				connection.set(new Connection(PacketFlow.CLIENTBOUND));
				channel.pipeline().addLast(new ChannelOutboundHandlerAdapter() {
					@Override
					public void write(ChannelHandlerContext context, Object message, ChannelPromise promise) {
						written.add(message);
						promise.setSuccess();
					}

					@Override
					public void flush(ChannelHandlerContext context) {
						written.add(FLUSH);
					}
				}).addLast("packet_handler", connection.get());
			}
		}).connect(address).sync().channel();
		channel.eventLoop().submit(() -> {}).sync();
		return new Line(connection.get(), channel, written);
	}

	@Test
	void sendsInOrder() throws InterruptedException {
		var line = open("order");
		var random = new Random(118);
		var expected = new ArrayList<>();
		for (int i = 0; i < 5000; i++) {
			var packet = new ServerboundSetCarriedItemPacket(i);
			boolean flush = random.nextInt(40) == 0;
			line.connection.send(packet, null, flush);
			expected.add(packet);
			if (flush) {
				expected.add(FLUSH);
			} else if (random.nextInt(60) == 0) {
				line.connection.flushChannel();
				expected.add(FLUSH);
			}
		}
		line.connection.flushChannel();
		expected.add(FLUSH);
		assertEquals(expected, line.settled());
	}

	/** What another thread sends because of a packet comes after it. */
	@Test
	void causesComeFirst() throws InterruptedException {
		var line = open("causes");
		for (int i = 0; i < 300; i++) {
			var cause = new ServerboundSetCarriedItemPacket(i);
			var effect = new ServerboundSetCarriedItemPacket(-i - 1);
			line.connection.send(cause, null, false);
			var other = new Thread(() -> line.connection.send(effect, null, true));
			other.start();
			other.join();
			var packets = line.settled().stream().filter(Packet.class::isInstance).toList();
			assertEquals(List.of(cause, effect), packets.subList(packets.size() - 2, packets.size()));
		}
	}

	@Test
	void closingDoesNotOvertake() throws InterruptedException {
		var line = open("closing");
		var last = new ServerboundSetCarriedItemPacket(8);
		line.connection.send(last, null, false);
		line.connection.disconnect(Component.empty());
		assertTrue(line.settled().contains(last));
	}

	@Test
	void waitingIsOn() throws InterruptedException {
		var line = open("waiting");
		line.connection.send(new ServerboundSetCarriedItemPacket(1), null, false);
		assertEquals(List.of(), line.settled(), "the mixin is not applied");
		line.connection.flushChannel();
		assertEquals(2, line.settled().size());
	}
}
