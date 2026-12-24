package de.raindancer118.damascium.mixin.start;

import de.raindancer118.damascium.start.ClassList;
import net.minecraft.client.main.Main;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Starts the helpers of {@link ClassList} before Minecraft does anything else. */
@Mixin(Main.class)
abstract class MainMixin {
	@Inject(method = "main", at = @At("HEAD"))
	private static void damascium$fetchClasses(String[] arguments, CallbackInfo ci) {
		ClassList.fetch("start");
	}
}
