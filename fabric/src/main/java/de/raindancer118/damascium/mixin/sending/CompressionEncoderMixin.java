package de.raindancer118.damascium.mixin.sending;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import de.raindancer118.damascium.sending.SharedCompression;
import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import net.minecraft.network.CompressionEncoder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** Sends large packets through {@link SharedCompression}, so that those for several players are compressed once. */
@Mixin(CompressionEncoder.class)
abstract class CompressionEncoderMixin {
	@Shadow
	private int threshold;

	@WrapMethod(method = "encode(Lio/netty/channel/ChannelHandlerContext;Lio/netty/buffer/ByteBuf;Lio/netty/buffer/ByteBuf;)V")
	private void damascium$compressOnce(ChannelHandlerContext context, ByteBuf packet, ByteBuf out, Operation<Void> encode) {
		if (packet.readableBytes() < Math.max(threshold, SharedCompression.MIN_BYTES)) {
			encode.call(context, packet, out);
		} else {
			SharedCompression.write(this, packet, out, () -> encode.call(context, packet, out));
		}
	}
}
