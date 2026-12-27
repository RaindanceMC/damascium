package de.raindancer118.damascium.mixin.shading;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import de.raindancer118.damascium.shading.Frame;
import net.minecraft.client.multiplayer.ClientLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Packs darken the sides of blocks themselves. */
@Mixin(ClientLevel.class)
abstract class ClientLevelMixin {
	@ModifyReturnValue(method = "getShade", at = @At("RETURN"))
	private float damascium$bright(float shade) {
		return Frame.shadesItself() ? 1 : shade;
	}
}
