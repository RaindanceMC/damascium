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

@Mixin(ClientLevel.class)
abstract class ClientLevelMixin implements BiomeAmbience.Holding, SkyColors.Holding {
	@Unique
	private BiomeAmbience damascium$ambience;
	@Unique
	private SkyColors damascium$haze;

	/** Other mods bring chunk caches of their own, which do not tell what happens in them. */
	@Unique
	private boolean damascium$hears() {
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
	public SkyColors damascium$haze() {
		if (damascium$haze == null) {
			damascium$haze = new SkyColors(damascium$hears());
		}
		return damascium$haze;
	}

	@WrapOperation(
			method = "getSkyColor",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/util/CubicSampler;gaussianSampleVec3(Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/util/CubicSampler$Vec3Fetcher;)Lnet/minecraft/world/phys/Vec3;"))
	private Vec3 damascium$mixOnce(Vec3 at, CubicSampler.Vec3Fetcher color, Operation<Vec3> original) {
		return RenderSystem.isOnRenderThread() ? damascium$haze().mix(at, color, ((ClientLevel) (Object) this).getBiomeManager())
				: original.call(at, color);
	}

	/** In full blocks nothing floats, so Minecraft does not ask for the biome there. */
	@WrapOperation(
			method = "doAnimateTick",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/world/level/block/state/BlockState;isCollisionShapeFullBlock(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)Z"))
	private boolean damascium$nothingFloats(BlockState state, BlockGetter level, BlockPos pos, Operation<Boolean> original) {
		return damascium$hears() && !damascium$ambience().mayFloat() || original.call(state, level, pos);
	}

	@WrapOperation(
			method = "doAnimateTick",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/multiplayer/ClientLevel;getFluidState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/material/FluidState;"))
	private FluidState damascium$fluidOfBlock(ClientLevel level, BlockPos pos, Operation<FluidState> original, @Local BlockState state) {
		return level.isDebug() ? original.call(level, pos) : state.getFluidState();
	}
}
