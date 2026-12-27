package de.raindancer118.damascium.mixin.sharing.light;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import de.raindancer118.damascium.sharing.SharedLight;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.chunk.storage.SerializableChunkData;
import net.minecraft.world.level.lighting.LevelLightEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Saves light without copying it, and lets loaded light share its bytes. See {@link SharedLight}. */
@Mixin(SerializableChunkData.class)
abstract class SerializableChunkDataMixin {
	@WrapOperation(method = "write", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/chunk/DataLayer;getData()[B"))
	private byte[] damascium$onlyRead(DataLayer layer, Operation<byte[]> original) {
		return SharedLight.read(layer);
	}

	/** Full light needs no bytes. */
	@WrapOperation(
			method = "read",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/world/level/lighting/LevelLightEngine;queueSectionData(Lnet/minecraft/world/level/LightLayer;Lnet/minecraft/core/SectionPos;Lnet/minecraft/world/level/chunk/DataLayer;)V"))
	private void damascium$share(LevelLightEngine engine, LightLayer which, SectionPos section, DataLayer layer, Operation<Void> original) {
		original.call(engine, which, section, layer.isDefinitelyHomogenous() ? layer : SharedLight.createLayer(SharedLight.read(layer)));
	}
}
