package de.raindancer118.damascium.mixin.world.load;

import de.raindancer118.damascium.world.HighestBlocks;
import java.util.List;
import java.util.Set;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Finds the heights of a new chunk with {@link HighestBlocks}, and does not search at all if a stored one has brought all of them along,
 * where Minecraft still goes down to the first block of each column. Theorems 32 and 36 of docs/proof/world.md.
 */
@Mixin(Heightmap.class)
abstract class HeightmapMixin {
	@Shadow
	private void setHeight(int x, int z, int height) {}

	@Inject(method = "primeHeightmaps", at = @At("HEAD"), cancellable = true)
	private static void damascium$search(ChunkAccess chunk, Set<Heightmap.Types> missing, CallbackInfo ci) {
		if (missing.isEmpty()) {
			ci.cancel();
		} else if (HighestBlocks.isPossible(chunk)) {
			var types = List.copyOf(missing);
			var maps = types.stream().map(chunk::getOrCreateHeightmapUnprimed).toArray(Heightmap[]::new);
			HighestBlocks.find(chunk, types, (map, x, y, z) -> ((HeightmapMixin) (Object) maps[map]).setHeight(x, z, y + 1));
			ci.cancel();
		}
	}
}
