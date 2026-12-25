package de.raindancer118.damascium.mixin.effects;

import de.raindancer118.damascium.effects.Effects;
import de.raindancer118.damascium.effects.Pieces;
import de.raindancer118.damascium.effects.Sway;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The living world goes on whenever the particles of the game do. */
@Mixin(ParticleEngine.class)
abstract class ParticleEngineMixin implements Effects.Holder {
	@Shadow
	protected ClientLevel level;

	@Inject(method = "tick", at = @At("TAIL"))
	private void damascium$tick(CallbackInfo ci) {
		Effects.tick(level);
	}

	/** NeoForge asks the block first, which may show something of its own. */
	@Inject(
			method = "destroy",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/world/level/block/state/BlockState;getShape(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/phys/shapes/VoxelShape;"),
			cancellable = true)
	private void damascium$burst(BlockPos pos, BlockState state, CallbackInfo ci) {
		if (Pieces.burst(pos, state)) {
			ci.cancel();
		}
	}

	/** In every tick in which somebody hits a block. */
	@Inject(method = "crack", at = @At("HEAD"))
	private void damascium$hit(BlockPos pos, Direction side, CallbackInfo ci) {
		Sway.hit(pos, pos.getX() + 0.5 + side.getStepX(), pos.getZ() + 0.5 + side.getStepZ());
	}

	/** Another world, or new textures. */
	@Inject(method = "clearParticles", at = @At("TAIL"))
	private void damascium$forgetColors(CallbackInfo ci) {
		Effects.forgetColors();
	}

	@Inject(method = "setLevel", at = @At("TAIL"))
	private void damascium$clear(CallbackInfo ci) {
		Effects.clear();
	}
}
