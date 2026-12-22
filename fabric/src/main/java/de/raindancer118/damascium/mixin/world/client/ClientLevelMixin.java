package de.raindancer118.damascium.mixin.world.client;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.systems.RenderSystem;
import de.raindancer118.damascium.world.Ambience;
import de.raindancer118.damascium.world.Haze;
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
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(ClientLevel.class)
abstract class ClientLevelMixin implements Ambience.Holding, Haze.Holding {
	@Unique
	private Ambience damascium$ambience;
	@Unique
	private Haze damascium$haze;

	@Shadow
	public abstract Holder<Biome> getUncachedNoiseBiome(int x, int y, int z);

	@Override
	public Ambience damascium$ambience() {
		if (damascium$ambience == null) {
			damascium$ambience = new Ambience(getUncachedNoiseBiome(0, 0, 0));
		}
		return damascium$ambience;
	}

	@Override
	public Haze damascium$haze() {
		if (damascium$haze == null) {
			damascium$haze = new Haze();
		}
		return damascium$haze;
	}

	@Redirect(method = "getSkyColor", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/CubicSampler;gaussianSampleVec3(Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/util/CubicSampler$Vec3Fetcher;)Lnet/minecraft/world/phys/Vec3;"))
	private Vec3 damascium$mixOnce(Vec3 at, CubicSampler.Vec3Fetcher color) {
		return RenderSystem.isOnRenderThread() ? damascium$haze().mix(at, color, ((ClientLevel) (Object) this).getBiomeManager()) : CubicSampler.gaussianSampleVec3(at, color);
	}

	/** In full blocks nothing floats, so Minecraft does not ask for the biome there. */
	@Redirect(method = "doAnimateTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;isCollisionShapeFullBlock(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)Z"))
	private boolean damascium$nothingFloats(BlockState state, BlockGetter level, BlockPos pos) {
		return !damascium$ambience().mayFloat() || state.isCollisionShapeFullBlock(level, pos);
	}

	@Redirect(method = "doAnimateTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/ClientLevel;getFluidState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/material/FluidState;"))
	private FluidState damascium$fluidOfBlock(ClientLevel level, BlockPos pos, @Local BlockState state) {
		return level.isDebug() ? level.getFluidState(pos) : state.getFluidState();
	}
}
