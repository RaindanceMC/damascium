package de.raindancer118.damascium.mixin.start;

import de.raindancer118.damascium.start.ClassList;
import java.util.concurrent.CompletableFuture;
import net.minecraft.server.WorldLoader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Whoever loads a world will play in it. */
@Mixin(WorldLoader.class)
abstract class WorldLoaderMixin {
	@Inject(method = "load", at = @At("HEAD"))
	private static void damascium$fetchClasses(CallbackInfoReturnable<CompletableFuture<?>> cir) {
		ClassList.fetch("join");
	}
}
