package de.raindancer118.damascium.mixin.world.idle;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import de.raindancer118.damascium.world.TickWait;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(MinecraftServer.class)
abstract class MinecraftServerMixin {
	@Shadow
	private long nextTickTimeNanos;
	@Unique
	private boolean damascium$waits;

	/** Everything else that waits here waits for something nobody announces. */
	@WrapMethod(method = "waitUntilNextTick")
	private void damascium$untilTheNextTick(Operation<Void> original) {
		damascium$waits = true;
		try {
			original.call();
		} finally {
			damascium$waits = false;
		}
	}

	@WrapOperation(
			method = "waitForTasks",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/util/thread/ReentrantBlockableEventLoop;waitForTasks()V"))
	private void damascium$sleep(MinecraftServer self, Operation<Void> original) {
		if (damascium$waits) {
			TickWait.sleep(nextTickTimeNanos);
		} else {
			original.call(self);
		}
	}
}
