package de.raindancer118.damascium.mixin;

import de.raindancer118.damascium.engine.PackedQuad;
import net.minecraft.client.renderer.block.model.BakedQuad;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** Keeps the packed form of a quad in the quad itself, so that every block with that model finds it without a lookup. */
@Mixin(BakedQuad.class)
abstract class BakedQuadMixin implements PackedQuad.Holder {
	@Unique
	private PackedQuad damascium$baked;

	@Override
	public PackedQuad damascium$baked() {
		return damascium$baked;
	}

	@Override
	public void damascium$baked(PackedQuad baked) {
		damascium$baked = baked;
	}
}
