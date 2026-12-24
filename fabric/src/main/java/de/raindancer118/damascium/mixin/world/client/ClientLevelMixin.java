package de.raindancer118.damascium.mixin.world.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.systems.RenderSystem;
import de.raindancer118.damascium.world.BiomeAmbience;
import de.raindancer118.damascium.world.SkyColors;
import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.util.CubicSampler;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Mixes the color of the sky with {@link SkyColors} and does not look for the particles of biomes where {@link BiomeAmbience} knows of
 * none.
 */
@Mixin(ClientLevel.class)
abstract class ClientLevelMixin implements BiomeAmbience.Holding, SkyColors.Holding {
	@Unique
	private BiomeAmbience damascium$ambience;
	@Unique
	private SkyColors damascium$skyColors;

	/** @return false if another mod has replaced the chunk cache, so that nobody tells when biomes come and go */
	@Unique
	private boolean damascium$isNotified() {
		return ((ClientLevel) (Object) this).getChunkSource().getClass() == ClientChunkCache.class;
	}

	@Shadow
	public abstract Holder<Biome> getUncachedNoiseBiome(int x, int y, int z);

	@Override
	public BiomeAmbience damascium$ambience() {
		if (damascium$ambience == null) {
			damascium$ambience = new BiomeAmbience(getUncachedNoiseBiome(0, 0, 0));
		}
		return damascium$ambience;
	}

	@Override
	public SkyColors damascium$skyColors() {
		if (damascium$skyColors == null) {
			damascium$skyColors = new SkyColors(damascium$isNotified());
		}
		return damascium$skyColors;
	}

	@WrapOperation(
			method = "getSkyColor",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/util/CubicSampler;gaussianSampleVec3(Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/util/CubicSampler$Vec3Fetcher;)Lnet/minecraft/world/phys/Vec3;"))
	private Vec3 damascium$mixOnce(Vec3 at, CubicSampler.Vec3Fetcher color, Operation<Vec3> original) {
		return RenderSystem.isOnRenderThread() ? damascium$skyColors().mix(at, color, ((ClientLevel) (Object) this).getBiomeManager())
				: original.call(at, color);
	}

	/** Claims that every block is a full one, because Minecraft does not ask for the biome of these. */
	@WrapOperation(
			method = "doAnimateTick",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/world/level/block/state/BlockState;isCollisionShapeFullBlock(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)Z"))
	private boolean damascium$skipAmbientParticles(BlockState state, BlockGetter level, BlockPos pos, Operation<Boolean> original) {
		return damascium$isNotified() && !damascium$ambience().mayHaveParticles() || original.call(state, level, pos);
	}

	/** Minecraft has just looked up the block, so its fluid does not have to be searched again. */
	@WrapOperation(
			method = "doAnimateTick",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/multiplayer/ClientLevel;getFluidState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/material/FluidState;"))
	private FluidState damascium$fluidOfBlock(ClientLevel level, BlockPos pos, Operation<FluidState> original, @Local BlockState state) {
		return level.isDebug() ? original.call(level, pos) : state.getFluidState();
	}
}
