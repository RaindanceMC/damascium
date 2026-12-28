package de.raindancer118.damascium.mixin.world.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import de.raindancer118.damascium.world.RainBiomes;
import de.raindancer118.damascium.world.SkyColors;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Searches for the biome of each column with rain or snow only once, see {@link RainBiomes}. */
@Mixin(LevelRenderer.class)
abstract class LevelRendererMixin {
	@WrapOperation(
			method = "renderSnowAndRain",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/world/level/Level;getBiome(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/core/Holder;"))
	private Holder<Biome> damascium$rememberBiome(Level level, BlockPos pos, Operation<Holder<Biome>> original) {
		var known = ((SkyColors.Holding) level).damascium$skyColors().rainBiomes();
		if (known == null) {
			return original.call(level, pos);
		}
		var biome = known.get(pos);
		if (biome == null) {
			biome = original.call(level, pos);
			known.lookAt(pos.getY());
			known.put(pos, biome);
		}
		return biome;
	}
}
