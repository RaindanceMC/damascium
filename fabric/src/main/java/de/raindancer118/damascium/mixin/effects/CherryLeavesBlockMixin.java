package de.raindancer118.damascium.mixin.effects;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import de.raindancer118.damascium.effects.Effects;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.CherryLeavesBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The petals of the game vanish on the ground, those of the living world stay there. */
@Mixin(CherryLeavesBlock.class)
abstract class CherryLeavesBlockMixin {
	@WrapWithCondition(
			method = "animateTick",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/util/ParticleUtils;spawnParticleBelow(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/util/RandomSource;Lnet/minecraft/core/particles/ParticleOptions;)V"))
	private boolean damascium$ownPetals(Level level, BlockPos pos, RandomSource random, ParticleOptions kind) {
		return !Effects.dropsLeaves();
	}
}
