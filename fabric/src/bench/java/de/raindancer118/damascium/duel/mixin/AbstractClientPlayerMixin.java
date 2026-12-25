package de.raindancer118.damascium.duel.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import de.raindancer118.damascium.duel.Studio;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Nobody without an account has a cape. The texture of an elytra has one as well, where capes expect it. */
@Mixin(AbstractClientPlayer.class)
abstract class AbstractClientPlayerMixin {
	@ModifyReturnValue(method = "getSkin", at = @At("RETURN"))
	private PlayerSkin duel$wearCape(PlayerSkin skin) {
		var cape = ResourceLocation.withDefaultNamespace("textures/entity/elytra.png");
		return Studio.wearsCape ? new PlayerSkin(skin.texture(), skin.textureUrl(), cape, cape, skin.model(), skin.secure()) : skin;
	}
}
