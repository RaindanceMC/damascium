package de.raindancer118.damascium.mixin.world.save;

import de.raindancer118.damascium.world.Packing;
import java.util.function.IntUnaryOperator;
import net.minecraft.core.IdMap;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.PalettedContainerRO;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PalettedContainer.class)
abstract class PalettedContainerMixin<T> {
	@Shadow
	public abstract void acquire();

	@Shadow
	public abstract void release();

	@Inject(method = "pack", at = @At("HEAD"), cancellable = true)
	private void damascium$packSingle(IdMap<T> ids, PalettedContainer.Strategy strategy, CallbackInfoReturnable<PalettedContainerRO.PackedData<T>> cir) {
		acquire();
		try {
			@SuppressWarnings("unchecked") var packed = Packing.packSingle((PalettedContainer<T>) (Object) this, ids, strategy);
			if (packed != null) {
				cir.setReturnValue(packed);
			}
		} finally {
			release();
		}
	}

	@Inject(method = "swapPalette", at = @At("HEAD"), cancellable = true)
	private static void damascium$renumber(int[] numbers, IntUnaryOperator renumbering, CallbackInfo ci) {
		Packing.renumber(numbers, renumbering);
		ci.cancel();
	}
}
