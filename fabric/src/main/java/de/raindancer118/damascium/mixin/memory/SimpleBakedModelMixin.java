package de.raindancer118.damascium.mixin.memory;

import de.raindancer118.damascium.memory.Baking;
import java.util.List;
import java.util.Map;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.SimpleBakedModel;
import net.minecraft.core.Direction;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Lets models share equal faces, see {@link QuadPool}. This happens at the end of the constructor, because its parameters are different
 * ones on Fabric and NeoForge.
 */
@Mixin(SimpleBakedModel.class)
abstract class SimpleBakedModelMixin {
	@Mutable
	@Shadow
	@Final
	protected List<BakedQuad> unculledFaces;
	@Mutable
	@Shadow
	@Final
	protected Map<Direction, List<BakedQuad>> culledFaces;

	@Inject(method = "<init>*", at = @At("RETURN"))
	private void damascium$share(CallbackInfo ci) {
		var pool = Baking.pool();
		if (pool != null) {
			unculledFaces = pool.share(unculledFaces);
			culledFaces = pool.share(culledFaces);
		}
	}
}
