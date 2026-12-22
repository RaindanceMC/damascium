package de.raindancer118.damascium.mixin.world.ai;

import java.util.EnumSet;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(GoalSelector.class)
abstract class GoalSelectorMixin {
	@Shadow
	private static boolean goalContainsAnyFlags(WrappedGoal goal, EnumSet<Goal.Flag> flags) {
		throw new AssertionError();
	}

	/** Hardly ever is anything disabled. */
	@Redirect(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/ai/goal/GoalSelector;goalContainsAnyFlags(Lnet/minecraft/world/entity/ai/goal/WrappedGoal;Ljava/util/EnumSet;)Z"))
	private boolean damascium$isDisabled(WrappedGoal goal, EnumSet<Goal.Flag> disabled) {
		return !disabled.isEmpty() && goalContainsAnyFlags(goal, disabled);
	}
}
