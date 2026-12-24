package de.raindancer118.damascium.duel.mixin;

import net.minecraft.server.packs.resources.SimpleReloadInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** -Dduel.listeners=true writes down how long each part of a reload takes. */
@Mixin(SimpleReloadInstance.class)
abstract class SimpleReloadInstanceMixin {
	@ModifyVariable(method = "create", at = @At("HEAD"), argsOnly = true)
	private static boolean duel$profile(boolean profile) {
		return profile || Boolean.getBoolean("duel.listeners");
	}
}
