package de.raindancer118.damascium.mixin.quality;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.helpers.Lamps;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The names over players and item frames can be switched off, and {@link Lamps} shine on everybody. */
@Mixin(EntityRenderer.class)
abstract class EntityRendererMixin {
	@ModifyExpressionValue(
			method = {
				"extractNameTags(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/client/renderer/entity/state/EntityRenderState;FDD)V",
				"extractRenderState(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/client/renderer/entity/state/EntityRenderState;F)V"},
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/renderer/entity/EntityRenderer;shouldShowName(Lnet/minecraft/world/entity/Entity;D)Z"))
	private boolean damascium$name(boolean isShown, @Local(argsOnly = true) Entity entity) {
		return isShown && (Settings.get().playerNames || !(entity instanceof Player))
				&& (Settings.get().itemFrameNames || !(entity instanceof ItemFrame));
	}

	@ModifyReturnValue(method = "getPackedLightCoords", at = @At("RETURN"))
	private int damascium$lamps(int packed, @Local(argsOnly = true) Entity entity) {
		return Lamps.count() == 0 ? packed : Lamps.brighten(packed, entity.getX(), entity.getY() + entity.getBbHeight() / 2, entity.getZ());
	}
}
