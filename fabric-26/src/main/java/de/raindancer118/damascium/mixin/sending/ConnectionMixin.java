package de.raindancer118.damascium.mixin.sending;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import de.raindancer118.damascium.sending.Outbox;
import io.netty.channel.Channel;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.EventLoop;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Lets packets wait in an {@link Outbox} until the next flush. Everything else that happens to the channel hands them over first.
 */
@Mixin(Connection.class)
abstract class ConnectionMixin {
	@Unique
	private static final String EXECUTE = "Lio/netty/channel/EventLoop;execute(Ljava/lang/Runnable;)V";
	@Unique
	private final Outbox damascium$outbox = new Outbox();
	@Shadow
	private Channel channel;

	@WrapOperation(method = "sendPacket", at = @At(value = "INVOKE", target = EXECUTE, remap = false))
	private void damascium$send(EventLoop loop, Runnable task, Operation<Void> execute, @Local(argsOnly = true) Packet<?> packet,
			@Local(argsOnly = true) ChannelFutureListener listener,
			@Local(argsOnly = true) boolean flush) {
		damascium$outbox.add(all -> execute.call(loop, all), task,
				flush || listener != null || packet instanceof ClientboundLevelChunkWithLightPacket);
	}

	@WrapOperation(method = "flush", at = @At(value = "INVOKE", target = EXECUTE, remap = false))
	private void damascium$flush(EventLoop loop, Runnable task, Operation<Void> execute) {
		damascium$outbox.add(all -> execute.call(loop, all), task, true);
	}

	@Inject(
			method = {"setupInboundProtocol", "setupOutboundProtocol", "setupCompression", "setupInboundCompression",
				"setupOutboundCompression", "setEncryptionKey", "setInboundEncryptionKey", "setOutboundEncryptionKey", "setReadOnly",
				"disconnect(Lnet/minecraft/network/DisconnectionDetails;)V", "disconnectNonBlocking"},
			at = @At("HEAD"))
	private void damascium$before(CallbackInfo info) {
		damascium$submit();
	}

	@Inject(
			method = "tick",
			at = @At(value = "INVOKE", target = "Lio/netty/channel/Channel;flush()Lio/netty/channel/Channel;", remap = false))
	private void damascium$beforeFlush(CallbackInfo info) {
		damascium$submit();
	}

	@Unique
	private void damascium$submit() {
		if (channel != null) {
			damascium$outbox.submit(channel.eventLoop());
		}
	}
}
