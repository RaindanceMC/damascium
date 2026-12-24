package de.raindancer118.damascium.mixin.sharing.light;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import de.raindancer118.damascium.sharing.SharedLight;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.lighting.SkyLightSectionStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Only reads the light above when Minecraft repeats its lowest layer, so the layer can go on sharing its bytes. */
@Mixin(SkyLightSectionStorage.class)
abstract class SkyLightSectionStorageMixin {
	@WrapOperation(
			method = "repeatFirstLayer",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/chunk/DataLayer;getData()[B"))
	private static byte[] damascium$onlyRead(DataLayer layer, Operation<byte[]> original) {
		return SharedLight.read(layer);
	}
}
