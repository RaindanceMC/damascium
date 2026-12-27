package de.raindancer118.damascium.mixin.shading;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import de.raindancer118.damascium.shading.Frame;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.server.level.ParticleStatus;
import net.minecraft.world.level.CardinalLighting;
import net.minecraft.world.level.ChunkPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Packs darken the sides of blocks themselves, and may want no drops on the ground. */
@Mixin(ClientLevel.class)
abstract class ClientLevelMixin {
	/** The same brightness on all sides. */
	@Unique
	private static final CardinalLighting damascium$BRIGHT = new CardinalLighting(1, 1, 1, 1, 1, 1);

	@Inject(method = "onChunkLoaded", at = @At("HEAD"))
	private void damascium$chunkArrived(ChunkPos pos, CallbackInfo ci) {
		Frame.chunkArrived(pos);
	}

	/** With the setting for few particles Minecraft leaves out exactly the drops, the sound stays. */
	@ModifyVariable(method = "tickWeatherEffects", at = @At("STORE"))
	private ParticleStatus damascium$drops(ParticleStatus particles) {
		return Frame.hidesDrops() ? ParticleStatus.MINIMAL : particles;
	}

	@ModifyReturnValue(method = "cardinalLighting", at = @At("RETURN"))
	private CardinalLighting damascium$bright(CardinalLighting own) {
		return Frame.shadesItself() ? damascium$BRIGHT : own;
	}
}
