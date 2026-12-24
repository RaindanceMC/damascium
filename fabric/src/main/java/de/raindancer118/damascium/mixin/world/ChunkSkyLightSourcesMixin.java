package de.raindancer118.damascium.mixin.world;

import de.raindancer118.damascium.world.SkyDepth;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.lighting.ChunkSkyLightSources;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Computes the sky light sources of a chunk with {@link SkyDepth}, which compares hardly any shapes. */
@Mixin(ChunkSkyLightSources.class)
abstract class ChunkSkyLightSourcesMixin {
	@Shadow
	@Final
	private int minY;

	@Shadow
	protected abstract void set(int index, int y);

	@Inject(method = "fillFrom", at = @At("HEAD"), cancellable = true)
	private void damascium$fill(ChunkAccess chunk, CallbackInfo ci) {
		var depths = SkyDepth.compute(chunk, minY);
		for (int column = 0; column < 256; column++) {
			set(column, depths[column]);
		}
		ci.cancel();
	}
}
