package de.raindancer118.damascium.mixin.world.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import de.raindancer118.damascium.world.RainBiomes;
import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.client.renderer.WeatherEffectRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Searches for the biome of each column with rain or snow only once, see {@link RainBiomes}. */
@Mixin(WeatherEffectRenderer.class)
abstract class RainBiomesMixin {
	/**
	 * Drops are asked for at other heights as well, and get no answer there. If the chunks belong to another mod, nobody tells when they
	 * change.
	 */
	@WrapOperation(
			method = "getPrecipitationAt",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/world/level/Level;getBiome(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/core/Holder;"))
	private Holder<Biome> damascium$rememberBiome(Level level, BlockPos pos, Operation<Holder<Biome>> original) {
		if (level.getChunkSource().getClass() != ClientChunkCache.class) {
			return original.call(level, pos);
		}
		var known = ((RainBiomes.Holding) level).damascium$rainBiomes();
		var biome = known.get(pos);
		if (biome == null) {
			biome = original.call(level, pos);
			known.put(pos, biome);
		}
		return biome;
	}
}
