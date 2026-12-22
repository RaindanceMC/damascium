package de.raindancer118.damascium.mixin.world.ai;

import java.util.List;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.target.DefendVillageTargetGoal;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(DefendVillageTargetGoal.class)
abstract class DefendVillageTargetGoalMixin {
	/** Every golem wants to know what every villager around thinks of every player around. Without players nobody has to be asked. */
	@Redirect(method = "canUse", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/world/level/Level;getNearbyEntities(Ljava/lang/Class;Lnet/minecraft/world/entity/ai/targeting/TargetingConditions;Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/phys/AABB;)Ljava/util/List;"))
	private <T extends LivingEntity> List<T> damascium$askOnlyAboutSomebody(Level level, Class<T> kind, TargetingConditions conditions, LivingEntity golem, AABB box) {
		for (var player : level.players()) {
			if (box.contains(player.getX(), player.getY(), player.getZ())) {
				return level.getNearbyEntities(kind, conditions, golem, box);
			}
		}
		return List.of();
	}
}
