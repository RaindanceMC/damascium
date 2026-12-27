package de.raindancer118.damascium.mixin.quality;

import de.raindancer118.damascium.helpers.LyingItems;
import net.minecraft.client.renderer.entity.state.ItemEntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** Remembers how an item lies until it is drawn. */
@Mixin(ItemEntityRenderState.class)
abstract class ItemEntityRenderStateMixin implements LyingItems.Lying {
	@Unique
	private boolean damascium$lies;
	@Unique
	private int damascium$id;
	@Unique
	private float damascium$tipped;

	@Override
	public void damascium$lie(boolean lies, int id, float tipped) {
		damascium$lies = lies;
		damascium$id = id;
		damascium$tipped = tipped;
	}

	@Override
	public boolean damascium$lies() {
		return damascium$lies;
	}

	@Override
	public int damascium$id() {
		return damascium$id;
	}

	@Override
	public float damascium$tipped() {
		return damascium$tipped;
	}
}
