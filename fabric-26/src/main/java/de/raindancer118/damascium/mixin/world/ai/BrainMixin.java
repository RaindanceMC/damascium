package de.raindancer118.damascium.mixin.world.ai;

import de.raindancer118.damascium.world.VillagerRoutine;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.behavior.BehaviorControl;
import net.minecraft.world.entity.schedule.Activity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Goes through the behaviors of a villager in the flat list of {@link VillagerRoutine} instead of maps inside of maps. */
@Mixin(Brain.class)
abstract class BrainMixin<E extends LivingEntity> {
	@Shadow
	@Final
	private Map<Integer, Map<Activity, Set<BehaviorControl<? super E>>>> availableBehaviorsByPriority;
	@Shadow
	@Final
	private Set<Activity> activeActivities;
	@Unique
	private VillagerRoutine<BehaviorControl<? super E>> damascium$routine;

	/** The only two methods that change which behaviors there are. */
	@Inject(method = {"addActivityAndRemoveMemoriesWhenStopped", "removeAllBehaviors"}, at = @At("RETURN"))
	private void damascium$invalidateRoutine(CallbackInfo ci) {
		damascium$routine = null;
	}

	@Unique
	private VillagerRoutine<BehaviorControl<? super E>> damascium$routine() {
		if (damascium$routine == null) {
			damascium$routine = new VillagerRoutine<>(availableBehaviorsByPriority);
		}
		return damascium$routine;
	}

	@Inject(method = {"addActivity", "addActivityAndRemoveMemoriesWhenStopped", "removeAllBehaviors"}, at = @At("RETURN"))
	private void damascium$forget(CallbackInfo ci) {
		damascium$routine = null;
	}

	@Inject(method = "startEachNonRunningBehavior", at = @At("HEAD"), cancellable = true)
	private void damascium$startStopped(ServerLevel level, E entity, CallbackInfo ci) {
		damascium$routine().startStopped(activeActivities, level, entity, level.getGameTime());
		ci.cancel();
	}

	@Inject(method = "getRunningBehaviors", at = @At("HEAD"), cancellable = true)
	private void damascium$collectRunning(CallbackInfoReturnable<List<BehaviorControl<? super E>>> cir) {
		var running = new ObjectArrayList<BehaviorControl<? super E>>();
		damascium$routine().addRunning(running);
		cir.setReturnValue(running);
	}
}
