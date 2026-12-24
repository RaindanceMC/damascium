package de.raindancer118.damascium.mixin.world.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import de.raindancer118.damascium.world.SkyColors;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.util.CubicSampler;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Mixes the color of the fog with {@link SkyColors}. */
@Mixin(FogRenderer.class)
abstract class FogRendererMixin {
	@WrapOperation(
			method = "setupColor",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/util/CubicSampler;gaussianSampleVec3(Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/util/CubicSampler$Vec3Fetcher;)Lnet/minecraft/world/phys/Vec3;"))
	private static Vec3 damascium$mixOnce(Vec3 at, CubicSampler.Vec3Fetcher color, Operation<Vec3> original,
			@Local(argsOnly = true) ClientLevel level) {
		return ((SkyColors.Holding) level).damascium$skyColors().mix(at, color, level.getBiomeManager());
	}
}
