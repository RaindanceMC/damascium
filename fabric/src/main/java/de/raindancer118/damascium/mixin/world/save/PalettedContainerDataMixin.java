package de.raindancer118.damascium.mixin.world.save;

import de.raindancer118.damascium.world.SectionPacking;
import net.minecraft.util.BitStorage;
import net.minecraft.world.level.chunk.Palette;
import net.minecraft.world.level.chunk.PalettedContainer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Moves the blocks of a section faster when its palette grows, which happens to every section with its first stone. */
@Mixin(PalettedContainer.Data.class)
abstract class PalettedContainerDataMixin<T> {
	@Inject(method = "copyFrom", at = @At("HEAD"), cancellable = true)
	@SuppressWarnings("unchecked")
	private void damascium$copyFrom(Palette<T> palette, BitStorage storage, CallbackInfo ci) {
		SectionPacking.copy(palette, storage, (PalettedContainer.Data<T>) (Object) this);
		ci.cancel();
	}
}
