package de.raindancer118.damascium.mixin.world.client;

import com.llamalad7.mixinextras.sugar.Local;
import de.raindancer118.damascium.world.Haze;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.util.CubicSampler;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(FogRenderer.class)
abstract class FogRendererMixin {
	@Redirect(method = "setupColor", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/CubicSampler;gaussianSampleVec3(Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/util/CubicSampler$Vec3Fetcher;)Lnet/minecraft/world/phys/Vec3;"))
	private static Vec3 damascium$mixOnce(Vec3 at, CubicSampler.Vec3Fetcher color, @Local(argsOnly = true) ClientLevel level) {
		return ((Haze.Holding) level).damascium$haze().mix(at, color, level.getBiomeManager());
	}
}
