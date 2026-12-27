package de.raindancer118.damascium.mixin.world.save;

import de.raindancer118.damascium.world.SectionPacking;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.util.BitStorage;
import net.minecraft.world.level.chunk.Palette;
import net.minecraft.world.level.chunk.PaletteResize;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.PalettedContainerRO;
import net.minecraft.world.level.chunk.Strategy;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Packs containers with a single value without going through their 4096 places, and all others with fewer lookups, see
 * {@link SectionPacking}.
 */
@Mixin(PalettedContainer.class)
abstract class PalettedContainerMixin<T> {
	@Shadow
	public abstract void acquire();

	@Shadow
	public abstract void release();

	/** One kind of thing needs no bits, whatever the strategy. */
	@Inject(method = "pack", at = @At("HEAD"), cancellable = true)
	private void damascium$packSingle(Strategy<T> strategy, CallbackInfoReturnable<PalettedContainerRO.PackedData<T>> cir) {
		acquire();
		try {
			@SuppressWarnings("unchecked")
			var value = SectionPacking.singleValue((PalettedContainer<T>) (Object) this);
			if (value != null) {
				cir.setReturnValue(new PalettedContainerRO.PackedData<>(new ArrayList<>(List.of(value)), Optional.empty(), 0));
			}
		} finally {
			release();
		}
	}

	@Inject(method = "reencodeContents", at = @At("HEAD"), cancellable = true)
	private static <T> void damascium$renumber(BitStorage storage, Palette<T> from, Palette<T> to, CallbackInfoReturnable<int[]> cir) {
		var numbers = new int[storage.getSize()];
		storage.unpack(numbers);
		var fits = PaletteResize.<T>noResizeExpected();
		SectionPacking.renumber(numbers, number -> to.idFor(from.valueFor(number), fits));
		cir.setReturnValue(numbers);
	}
}
