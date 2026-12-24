package de.raindancer118.damascium.duel.check.mixin;

import de.raindancer118.damascium.duel.check.Compare;
import de.raindancer118.damascium.world.SkyColors;
import net.minecraft.util.CubicSampler;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The color of sky and fog between several biomes. */
@Mixin(value = SkyColors.class, remap = false)
abstract class SkyColorsCheck {
	@Inject(method = "mix", at = @At("RETURN"))
	private void duel$mixed(Vec3 at, CubicSampler.Vec3Fetcher color, BiomeManager source, CallbackInfoReturnable<Vec3> cir) {
		Compare.haze(at, color, cir.getReturnValue());
	}
}
