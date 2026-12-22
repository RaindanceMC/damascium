package de.raindancer118.damascium.mixin;

import de.raindancer118.damascium.engine.Baked;
import net.minecraft.client.renderer.block.model.BakedQuad;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(BakedQuad.class)
abstract class BakedQuadMixin implements Baked.Holder {
	@Unique
	private Baked damascium$baked;

	@Override
	public Baked damascium$baked() {
		return damascium$baked;
	}

	@Override
	public void damascium$baked(Baked baked) {
		damascium$baked = baked;
	}
}
