package de.raindancer118.damascium.sending;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.PooledByteBufAllocator;
import io.netty.buffer.Unpooled;
import java.nio.ByteOrder;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Random;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

class LongArraysTest {
	/** The longest one twice. */
	private static final int ROOM = 1 << 16;

	/** All kinds of buffers a packet may be in. */
	@SuppressWarnings("deprecation")
	private static Map<String, Supplier<ByteBuf>> buffers() {
		var buffers = new LinkedHashMap<String, Supplier<ByteBuf>>();
		buffers.put("heap", () -> PooledByteBufAllocator.DEFAULT.heapBuffer(8));
		buffers.put("direct", () -> PooledByteBufAllocator.DEFAULT.directBuffer(8));
		buffers.put("unpooled", () -> Unpooled.buffer(8));
		buffers.put("unpooled direct", () -> Unpooled.directBuffer(8));
		buffers.put("fixed", () -> Unpooled.wrappedBuffer(new byte[ROOM]).clear());
		buffers.put("in the middle", () -> Unpooled.wrappedBuffer(new byte[ROOM + 5], 5, ROOM).clear());
		buffers.put("slice", () -> PooledByteBufAllocator.DEFAULT.directBuffer(ROOM + 5).slice(5, ROOM).clear());
		buffers.put("composite", () -> Unpooled.compositeBuffer().addComponent(Unpooled.buffer(100, 100).writerIndex(100))
				.addComponent(Unpooled.buffer(ROOM, ROOM).writerIndex(ROOM)).clear());
		buffers.put("empty composite", Unpooled::compositeBuffer);
		buffers.put("other order", () -> Unpooled.buffer(8).order(ByteOrder.LITTLE_ENDIAN));
		buffers.put("other order, direct", () -> Unpooled.directBuffer(8).order(ByteOrder.LITTLE_ENDIAN));
		return buffers;
	}

	private static long[] numbers(Random random, int length) {
		return random.longs(length).toArray();
	}

	@Test
	void writesAndReadsTheSame() {
		var random = new Random(4);
		buffers().forEach((kind, buffer) -> {
			for (int length : new int[] {0, 1, 15, 16, 17, 37, 256, 1024, 2048}) {
				var numbers = numbers(random, length);
				int before = random.nextInt(9);
				var ours = new FriendlyByteBuf(buffer.get());
				var minecrafts = new FriendlyByteBuf(buffer.get());
				ours.writeZero(before);
				minecrafts.writeZero(before);
				assertSame(ours, ours.writeLongArray(numbers));
				ours.writeFixedSizeLongArray(numbers);
				minecrafts.writeVarInt(length);
				for (int i = 0; i < 2 * length; i++) {
					minecrafts.writeLong(numbers[i % length]);
				}
				assertEquals(ByteBufUtil.hexDump(minecrafts), ByteBufUtil.hexDump(ours), kind + " " + length);
				ours.writeByte(7);
				ours.skipBytes(before);
				assertArrayEquals(numbers, ours.readLongArray(), kind);
				var again = new long[length];
				assertSame(again, ours.readFixedSizeLongArray(again), kind);
				assertArrayEquals(numbers, again, kind);
				assertEquals(7, ours.readByte());
				ours.release();
				minecrafts.release();
			}
		});
	}

	@Test
	void takesTheShortWay() {
		for (var kind : new String[] {"heap", "direct", "fixed", "slice"}) {
			var buffer = buffers().get(kind).get();
			assertTrue(LongArrays.write(buffer, new long[256]), kind);
			assertTrue(LongArrays.read(buffer, new long[256], 256), kind);
			buffer.release();
		}
		assertFalse(LongArrays.write(buffers().get("composite").get(), new long[256]));
	}

	@Test
	void isUsed() {
		var asked = new boolean[1];
		// Minecraft writes one number after the other and never asks for the place
		var buffer = new FriendlyByteBuf(Unpooled.buffer(4096)) {
			@Override
			public boolean hasArray() {
				asked[0] = true;
				return super.hasArray();
			}
		};
		buffer.writeFixedSizeLongArray(new long[256]);
		assertTrue(asked[0], "the mixin is not applied");
	}

	@Test
	void failsLikeMinecraft() {
		assertThrows(IndexOutOfBoundsException.class,
				() -> new FriendlyByteBuf(Unpooled.wrappedBuffer(new byte[100]).clear()).writeFixedSizeLongArray(new long[256]));
		var cut = new FriendlyByteBuf(Unpooled.buffer()).writeFixedSizeLongArray(new long[256]);
		cut.writerIndex(cut.writerIndex() - 1);
		assertThrows(IndexOutOfBoundsException.class, () -> cut.readFixedSizeLongArray(new long[256]));
	}
}
