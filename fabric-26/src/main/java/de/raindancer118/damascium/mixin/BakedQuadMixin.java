package de.raindancer118.damascium.mixin;

import de.raindancer118.damascium.engine.PackedQuad;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** A record may have no further fields in Java, but the virtual machine does not mind. */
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
