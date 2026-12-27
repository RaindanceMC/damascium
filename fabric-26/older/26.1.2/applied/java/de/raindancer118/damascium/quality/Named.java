package de.raindancer118.damascium.quality;

import de.raindancer118.damascium.Bare;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;

/** Tells whether Minecraft wants to draw the name of an entity. */
final class Named extends EntityRenderer<Entity, EntityRenderState> {
	private Named() {
		super(null);
	}

	/** The name is only one of many things that are asked for at once here. */
	boolean names(Entity entity) {
		var flags = new SynchedEntityData.DataItem<>(new EntityDataAccessor<>(0, EntityDataSerializers.BYTE), (byte) 0);
		var data = Bare.make(SynchedEntityData.class);
		Bare.put(data, SynchedEntityData.class, "itemsById", new SynchedEntityData.DataItem<?>[] {flags});
		Bare.put(entity, Entity.class, "entityData", data);
		Bare.put(entity, Entity.class, "dimensions", EntityDimensions.fixed(1, 1));
		var state = createRenderState();
		try {
			extractRenderState(entity, state, 0);
		} catch (NullPointerException | IndexOutOfBoundsException afterwards) {
			// Where the name belongs and what comes then need a whole entity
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
