package de.raindancer118.damascium.engine;

import de.raindancer118.damascium.LoaderSettings;
import de.raindancer118.damascium.Nowhere;
import net.minecraft.world.level.CardinalLighting;
import net.neoforged.neoforge.model.data.ModelDataManager;

/** Where the sides of blocks are as bright as in one of the dimensions, and no block entity has anything to say to its model. */
abstract class Lit extends Nowhere {
	static {
		LoaderSettings.load();
	}

	private ModelDataManager modelData;

	abstract boolean isNether();

	@Override
	public CardinalLighting cardinalLighting() {
		return isNether() ? CardinalLighting.NETHER : CardinalLighting.DEFAULT;
	}

	@Override
	public ModelDataManager getModelDataManager() {
		return modelData == null ? modelData = new ModelDataManager(this) : modelData;
	}
}
