package de.raindancer118.damascium.mixin.sharing;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import de.raindancer118.damascium.sharing.SharedContainer;
import de.raindancer118.damascium.sharing.UniformSections;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.Strategy;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Makes copies of a container share its data until one of them writes. Applied late, in case another mod replaces one of the methods that
 * write. See {@link SharedContainer}.
 */
@Mixin(value = PalettedContainer.class, priority = 1500)
abstract class PalettedContainerMixin<T> implements SharedContainer<T> {
	@Shadow
	public volatile PalettedContainer.Data<T> data;
	@Shadow
	@Final
	private Strategy<T> strategy;
	/** The data that somebody else has as well, or null. Written under the lock of the container, read by whoever writes blocks. */
	@Unique
	private volatile PalettedContainer.Data<T> damascium$shared;

	@Override
	public PalettedContainer.Data<T> damascium$share() {
		synchronized (this) {
			damascium$shared = data;
			return data;
		}
	}

	@Override
	public void damascium$adopt(PalettedContainer.Data<T> shared) {
		synchronized (this) {
			damascium$shared = shared;
			data = shared;
		}
	}

	@Override
	public void damascium$ensureOwned() {
		if (data != damascium$shared) {
			return;
		}
		synchronized (this) {
			data = UniformSections.copy(data);
			// Holding on to them would keep the old data alive
			damascium$shared = null;
		}
	}

	@WrapMethod(method = "copy")
	@SuppressWarnings("unchecked")
	private PalettedContainer<T> damascium$copyLater(Operation<PalettedContainer<T>> original) {
		var shared = damascium$share();
		var copy = new PalettedContainer<>(strategy, shared.configuration(), shared.storage(), shared.palette());
		((SharedContainer<T>) copy).damascium$adopt(shared);
		return copy;
	}

	@Inject(method = {"<init>*", "read"}, at = @At("RETURN"))
	private void damascium$shareUniform(CallbackInfo ci) {
		var uniform = UniformSections.of(data);
		if (uniform != null) {
			damascium$adopt(uniform);
		}
	}

	@Inject(method = {"set(ILjava/lang/Object;)V", "read", "fillUnchecked"}, at = @At("HEAD"))
	private void damascium$ownToWrite(CallbackInfo ci) {
		damascium$ensureOwned();
	}

	@Inject(method = "getAndSet(ILjava/lang/Object;)Ljava/lang/Object;", at = @At("HEAD"))
	private void damascium$ownToReplace(CallbackInfoReturnable<T> cir) {
		damascium$ensureOwned();
	}
}
