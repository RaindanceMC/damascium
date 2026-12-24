package de.raindancer118.damascium.mixin.sharing;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import de.raindancer118.damascium.sharing.UniformSections;
import de.raindancer118.damascium.sharing.SharedContainer;
import net.minecraft.core.IdMap;
import net.minecraft.world.level.chunk.PalettedContainer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Late, in case another mod replaces one of the methods that write. */
@Mixin(value = PalettedContainer.class, priority = 1500)
abstract class PalettedContainerMixin<T> implements SharedContainer<T> {
	@Shadow
	public volatile PalettedContainer.Data<T> data;
	@Shadow
	@Final
	private IdMap<T> registry;
	@Shadow
	@Final
	private PalettedContainer.Strategy strategy;
	/** What somebody else has as well. Written under the lock of the container, read by whoever writes blocks. */
	@Unique
	private volatile PalettedContainer.Data<T> damascium$shared;

	@Override
	public PalettedContainer.Data<T> damascium$share() {
		synchronized (this) {
			return damascium$shared = data;
		}
	}

	@Override
	public void damascium$take(PalettedContainer.Data<T> shared) {
		synchronized (this) {
			damascium$shared = shared;
			data = shared;
		}
	}

	@Override
	@SuppressWarnings("unchecked")
	public void damascium$own() {
		if (data != damascium$shared) {
			return;
		}
		synchronized (this) {
			data = SharedContainer.copy(data, registry, (PalettedContainer<T>) (Object) this);
			// Would keep the old ones alive
			damascium$shared = null;
		}
	}

	@WrapMethod(method = "copy")
	@SuppressWarnings("unchecked")
	private PalettedContainer<T> damascium$copyLater(Operation<PalettedContainer<T>> original) {
		var shared = damascium$share();
		var copy = new PalettedContainer<>(registry, strategy, shared);
		((SharedContainer<T>) copy).damascium$take(shared);
		return copy;
	}

	@Inject(method = {"<init>*", "read"}, at = @At("RETURN"))
	private void damascium$likeOthers(CallbackInfo ci) {
		var alike = UniformSections.of(data, registry);
		if (alike != null) {
			damascium$take(alike);
		}
	}

	@Inject(method = {"set(ILjava/lang/Object;)V", "read"}, at = @At("HEAD"))
	private void damascium$ownToWrite(CallbackInfo ci) {
		damascium$own();
	}

	@Inject(method = "getAndSet(ILjava/lang/Object;)Ljava/lang/Object;", at = @At("HEAD"))
	private void damascium$ownToReplace(CallbackInfoReturnable<T> cir) {
		damascium$own();
	}
}
