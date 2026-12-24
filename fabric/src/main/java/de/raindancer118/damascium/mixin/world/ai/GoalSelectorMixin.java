package de.raindancer118.damascium.mixin.world.ai;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.EnumSet;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(GoalSelector.class)
abstract class GoalSelectorMixin {
	/** Hardly ever is anything disabled. */
	@WrapOperation(
			method = "tick",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/world/entity/ai/goal/GoalSelector;goalContainsAnyFlags(Lnet/minecraft/world/entity/ai/goal/WrappedGoal;Ljava/util/EnumSet;)Z"))
	private boolean damascium$isDisabled(WrappedGoal goal, EnumSet<Goal.Flag> disabled, Operation<Boolean> original) {
		return !disabled.isEmpty() && original.call(goal, disabled);
	}
}
