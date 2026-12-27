package de.raindancer118.damascium.engine;

import net.minecraft.world.level.block.state.BlockState;

/** What a shader pack wants from the meshes of the terrain, and what else is drawn because of it. */
interface PackLook {
	/** @return see BlockMark, without the place */
	int mark(BlockState state);

	/** @return the same for the liquid in it */
	int liquidMark(BlockState state);

	/** @return the layer that the pack wants for a block, or what comes in */
	int layer(BlockState state, int layer);

	/** How much darker corners between blocks are, 1 as with Minecraft. */
	float occlusion();

	/** Whether shadows fall into the picture from everywhere, so that everything has to be there. */
	boolean everyShadow();

	/** What throws shadows, or null. */
	ShadowLight light();

	/** Whether the shadow map is being drawn right now. */
	boolean isShadow();
}
