package de.raindancer118.damascium.mixin.world.save;

import de.raindancer118.damascium.world.SectionPacking;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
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
	private void damascium$packSingle(IdMap<T> ids, PalettedContainer.Strategy strategy,
			CallbackInfoReturnable<PalettedContainerRO.PackedData<T>> cir) {
		acquire();
		try {
			@SuppressWarnings("unchecked")
			var only = SectionPacking.only((PalettedContainer<T>) (Object) this);
			if (only != null && strategy.calculateBitsForSerialization(ids, 1) == 0) {
				cir.setReturnValue(new PalettedContainerRO.PackedData<>(new ArrayList<>(List.of(only)), Optional.empty()));
			}
		} finally {
			release();
		}
	}

	@Inject(method = "swapPalette", at = @At("HEAD"), cancellable = true)
	private static void damascium$renumber(int[] numbers, IntUnaryOperator renumbering, CallbackInfo ci) {
		SectionPacking.renumber(numbers, renumbering);
		ci.cancel();
	}
}
