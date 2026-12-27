package de.raindancer118.damascium.duel.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import de.raindancer118.damascium.duel.Studio;
import java.util.Optional;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.ClientAsset;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerSkin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Nobody without an account has a cape. */
@Mixin(AbstractClientPlayer.class)
abstract class AbstractClientPlayerMixin {
	@ModifyReturnValue(method = "getSkin", at = @At("RETURN"))
	private PlayerSkin duel$wearCape(PlayerSkin skin) {
		if (!Studio.wearsCape) {
			return skin;
		}
		var cape = new ClientAsset.ResourceTexture(Identifier.fromNamespaceAndPath("damascium_duel", "entity/cape"));
		return skin.with(PlayerSkin.Patch.create(Optional.empty(), Optional.of(cape), Optional.empty(), Optional.empty()));
	}
}
