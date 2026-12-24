package de.raindancer118.damascium.mixin.world;

import de.raindancer118.damascium.ThreadPriority;
import java.util.concurrent.ForkJoinPool;
import net.minecraft.Util;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(Util.class)
abstract class UtilMixin {
	/** Other mods bring their own threads, then there is nothing to do. */
	@ModifyArg(
			method = "makeExecutor",
			require = 0,
			at = @At(
					value = "INVOKE",
					remap = false,
					target = "Ljava/util/concurrent/ForkJoinPool;<init>(ILjava/util/concurrent/ForkJoinPool$ForkJoinWorkerThreadFactory;Ljava/lang/Thread$UncaughtExceptionHandler;Z)V"))
	private static ForkJoinPool.ForkJoinWorkerThreadFactory damascium$stepBack(ForkJoinPool.ForkJoinWorkerThreadFactory original) {
		return ThreadPriority.helpers(original);
	}
}
