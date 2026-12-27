package de.raindancer118.damascium.quality;

import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;

/** Tells whether Minecraft wants to draw the name of an entity. */
final class Named extends EntityRenderer<Entity, EntityRenderState> {
	private Named() {
		super(null);
	}

	boolean names(Entity entity) {
		var state = createRenderState();
		try {
			extractNameTags(entity, state, 0, 64, 0);
		} catch (NullPointerException afterwards) {
			// Where the name belongs needs a whole entity
		}
		return state.nameTag != null;
	}

	@Override
	protected boolean shouldShowName(Entity entity, double distance) {
		return true;
	}

	@Override
	protected Component getNameTag(Entity entity) {
		return Component.empty();
	}

	@Override
	public EntityRenderState createRenderState() {
		return new EntityRenderState();
	}
}
