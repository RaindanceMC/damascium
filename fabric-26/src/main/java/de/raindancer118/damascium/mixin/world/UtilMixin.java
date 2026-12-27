package de.raindancer118.damascium.mixin.world;

import de.raindancer118.damascium.ThreadPriority;
import java.util.concurrent.ForkJoinPool;
import net.minecraft.util.Util;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Gives Minecraft's worker threads a lower priority, so that they do not take time away from the render and the server thread. */
@Mixin(Util.class)
abstract class UtilMixin {
	/** Not required, because other mods replace the thread pool by their own. */
	@ModifyArg(
			method = "makeExecutor",
			require = 0,
			at = @At(
					value = "INVOKE",
					remap = false,
					target = "Ljava/util/concurrent/ForkJoinPool;<init>(ILjava/util/concurrent/ForkJoinPool$ForkJoinWorkerThreadFactory;Ljava/lang/Thread$UncaughtExceptionHandler;Z)V"))
	private static ForkJoinPool.ForkJoinWorkerThreadFactory damascium$lowerPriority(ForkJoinPool.ForkJoinWorkerThreadFactory original) {
		return ThreadPriority.helpers(original);
	}
}
