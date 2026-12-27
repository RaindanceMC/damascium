package de.raindancer118.damascium.models;

import net.minecraft.client.model.Model;
import net.minecraft.resources.Identifier;

/** The boxes of a model that have a texture of their own. It moves like the whole one, but everything else is left out. */
final class PaintedModel<S> extends Model<S> {
	final Identifier texture;
	private final Model<? super S> whole;

	PaintedModel(Model<? super S> whole, Identifier texture) {
		super(whole.root(), whole.renderType());
		this.whole = whole;
		this.texture = texture;
	}

	@Override
	public void setupAnim(S state) {
		whole.setupAnim(state);
	}

	boolean isOf(Model<?> model, Identifier texture) {
		return whole == model && this.texture.equals(texture);
	}
}
