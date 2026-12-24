package de.raindancer118.damascium.mixin.world.load;

import java.util.Set;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Does not search for the heights of a stored chunk if it has brought all of them along. Minecraft still goes down to the first block of
 * each column. Theorem 32 of docs/proof/world.md.
 */
@Mixin(Heightmap.class)
abstract class HeightmapMixin {
	@Inject(method = "primeHeightmaps", at = @At("HEAD"), cancellable = true)
	private static void damascium$skipIfNoneMissing(ChunkAccess chunk, Set<Heightmap.Types> missing, CallbackInfo ci) {
		if (missing.isEmpty()) {
			ci.cancel();
		}
	}
}
