package de.raindancer118.damascium.effects;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;

/** A model with only some of its quads. */
record PartialModel(BlockStateModel whole, Predicate<BakedQuad> isWanted) implements BlockStateModel {
	@Override
	public void collectParts(RandomSource random, List<BlockStateModelPart> output) {
		var all = new ArrayList<BlockStateModelPart>();
		whole.collectParts(random, all);
		all.forEach(one -> output.add(new Less(one, isWanted)));
	}

	@Override
	public Material.Baked particleMaterial() {
		return whole.particleMaterial();
	}

	@Override
	public int materialFlags() {
		return whole.materialFlags();
	}

	/** The same for a part of it. */
	private record Less(BlockStateModelPart all, Predicate<BakedQuad> isWanted) implements BlockStateModelPart {
		@Override
		public List<BakedQuad> getQuads(Direction direction) {
			return all.getQuads(direction).stream().filter(isWanted).toList();
		}

		@Override
		public boolean useAmbientOcclusion() {
			return all.useAmbientOcclusion();
		}

		@Override
		public Material.Baked particleMaterial() {
			return all.particleMaterial();
		}

		@Override
		public int materialFlags() {
			return all.materialFlags();
		}
	}
}
