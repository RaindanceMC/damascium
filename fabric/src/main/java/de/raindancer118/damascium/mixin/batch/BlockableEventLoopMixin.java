package de.raindancer118.damascium.mixin.batch;

import de.raindancer118.damascium.batch.TaskCounter;
import net.minecraft.client.Minecraft;
import net.minecraft.util.thread.BlockableEventLoop;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Counts the tasks of the client for {@link TaskCounter}. */
@Mixin(BlockableEventLoop.class)
abstract class BlockableEventLoopMixin {
	@Inject(method = "doRunTask", at = @At("HEAD"))
	private void damascium$count(Runnable task, CallbackInfo ci) {
		if ((Object) this instanceof Minecraft) {
			TaskCounter.count++;
		}
	}
}
