package de.raindancer118.damascium.mixin.sending;

import de.raindancer118.damascium.sending.LongArrays;
import net.minecraft.network.FriendlyByteBuf;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Writes and reads arrays of numbers with {@link LongArrays}. */
@Mixin(FriendlyByteBuf.class)
abstract class FriendlyByteBufMixin {
	@Inject(
			method = "writeLongArray",
			cancellable = true,
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/network/FriendlyByteBuf;writeVarInt(I)Lnet/minecraft/network/FriendlyByteBuf;",
					shift = At.Shift.AFTER))
	private void damascium$writeAll(long[] numbers, CallbackInfoReturnable<FriendlyByteBuf> cir) {
		var self = (FriendlyByteBuf) (Object) this;
		if (LongArrays.write(self, numbers)) {
			cir.setReturnValue(self);
		}
	}

	/** Only for callers who bring an array of the right length, as sections do. */
	@Inject(method = "readLongArray([JI)[J", cancellable = true, at = @At("HEAD"))
	private void damascium$readAll(long[] numbers, int most, CallbackInfoReturnable<long[]> cir) {
		if (numbers == null) {
			return;
		}
		var self = (FriendlyByteBuf) (Object) this;
		int start = self.readerIndex();
		if (LongArrays.read(self, numbers, self.readVarInt())) {
			cir.setReturnValue(numbers);
		} else {
			self.readerIndex(start);
		}
	}
}
