package de.raindancer118.damascium.mixin.effects;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import de.raindancer118.damascium.effects.Effects;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.FallingParticlesLeavesBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The leaves of the game vanish on the ground, those of the living world stay there. */
@Mixin(FallingParticlesLeavesBlock.class)
abstract class FallingParticlesLeavesBlockMixin {
	@WrapWithCondition(
			method = "makeFallingLeavesParticles",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/world/level/block/FallingParticlesLeavesBlock;spawnFallingLeavesParticle(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/util/RandomSource;)V"))
	private boolean damascium$ownLeaves(FallingParticlesLeavesBlock leaves, Level level, BlockPos pos, RandomSource random) {
		return !Effects.dropsLeaves();
	}
}
