package de.raindancer118.damascium.duel.check.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import de.raindancer118.damascium.duel.check.Compare;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The biome that decides between rain and snow. */
@Mixin(value = LevelRenderer.class, priority = 2000)
abstract class RainfallCheck {
	@WrapOperation(
			method = "renderSnowAndRain",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/world/level/Level;getBiome(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/core/Holder;"))
	private Holder<Biome> duel$rain(Level level, BlockPos pos, Operation<Holder<Biome>> original) {
		var found = original.call(level, pos);
		Compare.rain(level, pos, found);
		return found;
	}
}
