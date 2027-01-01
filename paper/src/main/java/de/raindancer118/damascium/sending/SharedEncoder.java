package de.raindancer118.damascium.sending;

import io.netty.buffer.ByteBuf;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.papermc.crumple.compression.CrumpleCompressor;
import io.papermc.paper.network.ConnectionEvent;
import java.util.function.Supplier;
import net.minecraft.network.CompressionEncoder;

/** Sends large packets through {@link SharedCompression}, so that those for several players are compressed once. */
public final class SharedEncoder extends CompressionEncoder {
	private static final String NAME = "compress";

	private SharedEncoder(CrumpleCompressor compressor, int threshold) {
		super(compressor, threshold);
	}

	/**
	 * Takes the place of Paper's own once that is there.
	 * @param compressors makes one like those of Paper
	 */
	public static void watch(Channel channel, Supplier<CrumpleCompressor> compressors) {
		channel.pipeline().addFirst("damascium", new ChannelInboundHandlerAdapter() {
			@Override
			public void userEventTriggered(ChannelHandlerContext context, Object event) {
				var pipeline = context.pipeline();
				// One of another plugin may do more than compress
				if (event == ConnectionEvent.COMPRESSION_THRESHOLD_SET && pipeline.get(NAME) instanceof CompressionEncoder own
						&& own.getClass() == CompressionEncoder.class) {
					pipeline.replace(own, NAME, new SharedEncoder(compressors.get(), own.getThreshold()));
				}
				context.fireUserEventTriggered(event);
			}
		});
	}

	/** @return how many packets did not have to be compressed */
	public static long hits() {
		return SharedCompression.hits();
	}

	@Override
	protected void encode(ChannelHandlerContext context, ByteBuf packet, ByteBuf out) throws Exception {
		if (packet.readableBytes() < Math.max(getThreshold(), SharedCompression.MIN_BYTES)) {
			super.encode(context, packet, out);
		} else {
			SharedCompression.write(this, packet, out, () -> compress(context, packet, out));
		}
	}

	private void compress(ChannelHandlerContext context, ByteBuf packet, ByteBuf out) {
		try {
			super.encode(context, packet, out);
		} catch (RuntimeException failure) {
			throw failure;
		} catch (Exception failure) {
			throw new IllegalStateException(failure);
		}
	}
}
