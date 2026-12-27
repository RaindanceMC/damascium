package de.raindancer118.damascium.mixin;

import de.raindancer118.damascium.engine.ChangeCounter;
import net.minecraft.world.level.chunk.PalettedContainer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Counts in the only four methods that write. Late, in case another mod replaces one of them. */
@Mixin(value = PalettedContainer.class, priority = 1500)
abstract class PalettedContainerMixin implements ChangeCounter {
	@Unique
	private int damascium$changes;

	@Inject(method = {"set(ILjava/lang/Object;)V", "read", "fillUnchecked"}, at = @At("HEAD"))
	private void damascium$count(CallbackInfo ci) {
		damascium$changes++;
	}

	@Inject(method = "getAndSet(ILjava/lang/Object;)Ljava/lang/Object;", at = @At("HEAD"))
	private void damascium$countReplaced(CallbackInfoReturnable<Object> cir) {
		damascium$changes++;
	}

	@Override
	public int damascium$changes() {
		return damascium$changes;
	}
}
