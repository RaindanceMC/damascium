package de.raindancer118.damascium.mixin.sharing.light;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import de.raindancer118.damascium.sharing.SharedChunks;
import de.raindancer118.damascium.sharing.SharedLight;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.lighting.LevelLightEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Uses the bytes of a packet with light as they are, and offers them to the server in the same game. See {@link SharedChunks}. */
@Mixin(ClientPacketListener.class)
abstract class ClientPacketListenerMixin {
	@Shadow
	private ClientLevel level;

	@WrapOperation(method = "readSectionList", at = @At(value = "INVOKE", target = "clone()Ljava/lang/Object;"))
	private Object damascium$sameBytes(byte[] bytes, Operation<Object> original) {
		return bytes;
	}

	@WrapOperation(method = "readSectionList", at = @At(value = "NEW", target = "([B)Lnet/minecraft/world/level/chunk/DataLayer;"))
	private DataLayer damascium$share(byte[] bytes, Operation<DataLayer> original) {
		return SharedLight.createLayer(bytes);
	}

	@WrapOperation(
			method = "readSectionList",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/world/level/lighting/LevelLightEngine;queueSectionData(Lnet/minecraft/world/level/LightLayer;Lnet/minecraft/core/SectionPos;Lnet/minecraft/world/level/chunk/DataLayer;)V"))
	private void damascium$collect(LevelLightEngine engine, LightLayer which, SectionPos section, DataLayer layer,
			Operation<Void> original) {
		original.call(engine, which, section, layer);
		if (!layer.isDefinitelyHomogenous()) {
			SharedChunks.collectLight(which, section, SharedLight.read(layer));
		}
	}

	@Inject(method = "applyLightData", at = @At("RETURN"))
	private void damascium$shareWithServer(CallbackInfo ci) {
		SharedChunks.shareLight(Minecraft.getInstance().getSingleplayerServer(), level.dimension());
	}
}
