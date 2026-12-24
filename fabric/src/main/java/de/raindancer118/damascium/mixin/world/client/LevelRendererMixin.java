package de.raindancer118.damascium.mixin.world.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import de.raindancer118.damascium.world.SkyColors;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LevelRenderer.class)
abstract class LevelRendererMixin {
	@WrapOperation(
			method = "renderSnowAndRain",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/world/level/Level;getBiome(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/core/Holder;"))
	private Holder<Biome> damascium$searchOnce(Level level, BlockPos pos, Operation<Holder<Biome>> original) {
		var rainfall = ((SkyColors.Holding) level).damascium$haze().rainfall();
		if (rainfall == null) {
			return original.call(level, pos);
		}
		var biome = rainfall.get(pos);
		if (biome == null) {
			biome = original.call(level, pos);
			rainfall.put(pos, biome);
		}
		return biome;
	}
}
