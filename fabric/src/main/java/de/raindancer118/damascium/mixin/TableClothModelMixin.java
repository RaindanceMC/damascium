package de.raindancer118.damascium.mixin;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Create fills a plain map from all threads that build sections, and the game crashes when some of them see table cloths at once. */
@Pseudo
@Mixin(targets = "com.simibubi.create.content.logistics.tableCloth.TableClothModel", remap = false)
abstract class TableClothModelMixin {
	@Shadow(remap = false)
	@Final
	@Mutable
	private static Map<Object, Object> CORNERS;

	@Inject(method = "<clinit>", at = @At("TAIL"), require = 0)
	private static void damascium$shareCorners(CallbackInfo ci) {
		CORNERS = new ConcurrentHashMap<>();
	}
}
