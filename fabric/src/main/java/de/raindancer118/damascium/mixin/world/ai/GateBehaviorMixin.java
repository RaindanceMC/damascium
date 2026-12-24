package de.raindancer118.damascium.mixin.world.ai;

import de.raindancer118.damascium.world.VillagerRoutine;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.behavior.BehaviorControl;
import net.minecraft.world.entity.ai.behavior.GateBehavior;
import net.minecraft.world.entity.ai.behavior.ShufflingList;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Ticks the behaviors of a gate in simple loops. Minecraft makes two streams per villager and tick for a list of about five. */
@Mixin(GateBehavior.class)
abstract class GateBehaviorMixin<E extends LivingEntity> {
	@Shadow
	@Final
	private ShufflingList<BehaviorControl<? super E>> behaviors;

	@Shadow
	public abstract void doStop(ServerLevel level, E entity, long time);

	@Inject(method = "tickOrStop", at = @At("HEAD"), cancellable = true)
	private void damascium$tickRunning(ServerLevel level, E entity, long time, CallbackInfo ci) {
		if (!VillagerRoutine.tickRunning(behaviors, level, entity, time)) {
			doStop(level, entity, time);
		}
		ci.cancel();
	}
}
