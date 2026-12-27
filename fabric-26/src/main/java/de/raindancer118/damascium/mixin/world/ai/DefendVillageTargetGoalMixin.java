package de.raindancer118.damascium.mixin.world.ai;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.target.DefendVillageTargetGoal;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Lets a golem only ask the villagers around for their enemies if there is a player to talk about. Otherwise it searches for villagers in
 * vain. Lemma "golems" of docs/proof/world.md.
 */
@Mixin(DefendVillageTargetGoal.class)
abstract class DefendVillageTargetGoalMixin {
	@WrapOperation(
			method = "canUse",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/server/level/ServerLevel;getNearbyEntities(Ljava/lang/Class;Lnet/minecraft/world/entity/ai/targeting/TargetingConditions;Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/phys/AABB;)Ljava/util/List;"))
	private <T extends LivingEntity> List<T> damascium$onlyNearPlayers(ServerLevel level, Class<T> type,
			TargetingConditions conditions, LivingEntity golem, AABB box,
			Operation<List<T>> original) {
		for (var player : level.players()) {
			if (box.contains(player.getX(), player.getY(), player.getZ())) {
				return original.call(level, type, conditions, golem, box);
			}
		}
		return List.of();
	}
}
