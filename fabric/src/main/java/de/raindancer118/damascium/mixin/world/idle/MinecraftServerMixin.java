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

/** Lets the server thread sleep until the next tick instead of looking for work all the time, see {@link TickWait}. */
@Mixin(MinecraftServer.class)
abstract class MinecraftServerMixin {
	@Shadow
	private long nextTickTimeNanos;
	@Unique
	private boolean damascium$isWaitingForTick;

	/** Whoever else calls {@code waitForTasks} waits for something that nobody announces, and goes on looking for it. */
	@WrapMethod(method = "waitUntilNextTick")
	private void damascium$noteWaiting(Operation<Void> original) {
		damascium$isWaitingForTick = true;
		try {
			original.call();
		} finally {
			damascium$isWaitingForTick = false;
		}
	}

	@WrapOperation(
			method = "waitForTasks",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/util/thread/ReentrantBlockableEventLoop;waitForTasks()V"))
	private void damascium$sleep(MinecraftServer self, Operation<Void> original) {
		if (damascium$isWaitingForTick) {
			TickWait.sleepUntil(nextTickTimeNanos);
		} else {
			original.call(self);
		}
	}
}
