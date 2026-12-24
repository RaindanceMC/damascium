package de.raindancer118.damascium.mixin.world.idle;

import com.mojang.datafixers.util.Pair;
import de.raindancer118.damascium.world.TickWait;
import it.unimi.dsi.fastutil.objects.ObjectList;
import net.minecraft.server.level.ThreadedLevelLightEngine;
import net.minecraft.world.level.chunk.LightChunkGetter;
import net.minecraft.world.level.lighting.LevelLightEngine;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Wakes the server when there is light to compute. That work only begins once the server thread has seen it, and with {@link TickWait} it
 * no longer looks all the time.
 */
@Mixin(ThreadedLevelLightEngine.class)
abstract class ThreadedLevelLightEngineMixin extends LevelLightEngine {
	@Shadow
	@Final
	private ObjectList<Pair<?, Runnable>> lightTasks;
	@Unique
	private final TickWait damascium$tickWait = new TickWait();

	private ThreadedLevelLightEngineMixin(LightChunkGetter chunks, boolean hasBlockLight, boolean hasSkyLight) {
		super(chunks, hasBlockLight, hasSkyLight);
	}

	@Inject(method = "tryScheduleUpdate", at = @At("HEAD"))
	private void damascium$registerWaiter(CallbackInfo ci) {
		damascium$tickWait.registerWaiter();
	}

	@ModifyArg(
			method = "addTask(IILjava/util/function/IntSupplier;Lnet/minecraft/server/level/ThreadedLevelLightEngine$TaskType;Ljava/lang/Runnable;)V",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/server/level/ChunkTaskPriorityQueueSorter;message(Ljava/lang/Runnable;JLjava/util/function/IntSupplier;)Lnet/minecraft/server/level/ChunkTaskPriorityQueueSorter$Message;"))
	private Runnable damascium$wakeOnFirstTask(Runnable add) {
		return () -> {
			add.run();
			if (lightTasks.size() == 1) {
				damascium$tickWait.wake();
			}
		};
	}

	/** While an update is on its way, no other one is scheduled. So whatever it leaves behind has to be announced at its end. */
	@ModifyArg(
			method = "tryScheduleUpdate",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/util/thread/ProcessorMailbox;tell(Ljava/lang/Object;)V"))
	private Object damascium$wakeOnRemainingWork(Object update) {
		return (Runnable) () -> {
			((Runnable) update).run();
			if (!lightTasks.isEmpty() || hasLightWork()) {
				damascium$tickWait.wake();
			}
		};
	}
}
