package de.raindancer118.damascium.mixin.ui;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import de.raindancer118.damascium.engine.Engine;
import net.minecraft.client.server.IntegratedServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Slice;

/** The game would load thousands of chunks that are set, but further away than anything is drawn. */
@Mixin(IntegratedServer.class)
abstract class IntegratedServerMixin {
	@ModifyExpressionValue(
			method = "tickServer",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/OptionInstance;get()Ljava/lang/Object;", ordinal = 0),
			slice = @Slice(
					from = @At(
							value = "INVOKE",
							target = "Lnet/minecraft/client/Options;renderDistance()Lnet/minecraft/client/OptionInstance;")))
	private Object damascium$asFarAsItIsDrawn(Object distance) {
		return Math.min((Integer) distance, Engine.farthestInWorld());
	}
}
