package de.raindancer118.damascium.mixin.start;

import de.raindancer118.damascium.start.ClassList;
import java.util.concurrent.CompletableFuture;
import net.minecraft.server.WorldLoader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Loads the classes that playing needs as soon as a world is being loaded, see {@link ClassList}. */
@Mixin(WorldLoader.class)
abstract class WorldLoaderMixin {
	@Inject(method = "load", at = @At("HEAD"))
	private static void damascium$fetchClasses(CallbackInfoReturnable<CompletableFuture<?>> cir) {
		ClassList.fetch("join");
	}
}
