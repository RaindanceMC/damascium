package de.raindancer118.damascium.mixin.sending;

import de.raindancer118.damascium.sending.LongArrays;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.FriendlyByteBuf;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Writes and reads arrays of numbers with {@link LongArrays}. Everything that has many of them comes through these two methods, and how
 * many there are is written elsewhere.
 */
@Mixin(FriendlyByteBuf.class)
abstract class FriendlyByteBufMixin {
	@Inject(method = "writeFixedSizeLongArray(Lio/netty/buffer/ByteBuf;[J)V", cancellable = true, at = @At("HEAD"))
	private static void damascium$writeAll(ByteBuf buffer, long[] numbers, CallbackInfo ci) {
		if (LongArrays.write(buffer, numbers)) {
			ci.cancel();
		}
	}

	@Inject(method = "readFixedSizeLongArray(Lio/netty/buffer/ByteBuf;[J)[J", cancellable = true, at = @At("HEAD"))
	private static void damascium$readAll(ByteBuf buffer, long[] numbers, CallbackInfoReturnable<long[]> cir) {
		if (LongArrays.read(buffer, numbers, numbers.length)) {
			cir.setReturnValue(numbers);
		}
	}
}
