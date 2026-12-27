package de.raindancer118.damascium.engine;

import de.raindancer118.damascium.LoaderSettings;
import de.raindancer118.damascium.Nowhere;
import java.util.List;
import net.minecraft.client.renderer.block.model.BlockModelPart;
import net.minecraft.core.HolderSet;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.attribute.EnvironmentAttributeMap;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.dimension.DimensionType;
import net.neoforged.neoforge.model.data.ModelDataManager;

/** Where the sides of blocks are as bright as in one of the dimensions, and no block entity has anything to say to its model. */
abstract class Lit extends Nowhere {
	private static final DimensionType NETHER = type(DimensionType.CardinalLightType.NETHER);
	private static final DimensionType OTHERS = type(DimensionType.CardinalLightType.DEFAULT);

	private static DimensionType type(DimensionType.CardinalLightType light) {
		return new DimensionType(false, true, false, 1, -64, 384, 384, BlockTags.INFINIBURN_OVERWORLD, 0, null,
				DimensionType.Skybox.OVERWORLD, light, EnvironmentAttributeMap.EMPTY, HolderSet.direct());
	}

	static {
		LoaderSettings.load();
	}

	private ModelDataManager modelData;

	abstract boolean isNether();

	@Override
	public DimensionType dimensionType() {
		return isNether() ? NETHER : OTHERS;
	}

	@Override
	public ModelDataManager getModelDataManager() {
		return modelData == null ? modelData = new ModelDataManager(this) : modelData;
	}

	/** @return whether the block may get smooth light. NeoForge asks each part for itself later */
	static boolean maySmooth(BlockState state, List<BlockModelPart> parts) {
		return true;
	}
}
