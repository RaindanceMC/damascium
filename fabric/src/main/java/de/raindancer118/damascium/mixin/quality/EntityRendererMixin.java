package de.raindancer118.damascium.mixin.quality;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import de.raindancer118.damascium.Settings;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The names over players and item frames can be switched off. */
@Mixin(EntityRenderer.class)
abstract class EntityRendererMixin {
	@ModifyExpressionValue(
			method = "render",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/renderer/entity/EntityRenderer;shouldShowName(Lnet/minecraft/world/entity/Entity;)Z"))
	private boolean damascium$name(boolean isShown, @Local(argsOnly = true) Entity entity) {
		return isShown && (Settings.get().playerNames || !(entity instanceof Player))
				&& (Settings.get().itemFrameNames || !(entity instanceof ItemFrame));
	}
}
