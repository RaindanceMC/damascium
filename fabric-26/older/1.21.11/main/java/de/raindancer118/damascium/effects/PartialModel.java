package de.raindancer118.damascium.effects;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockModelPart;
import net.minecraft.client.renderer.block.model.BlockStateModel;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;

/** A model with only some of its quads. */
record PartialModel(BlockStateModel whole, Predicate<BakedQuad> isWanted) implements BlockStateModel {
	@Override
	public void collectParts(RandomSource random, List<BlockModelPart> output) {
		var all = new ArrayList<BlockModelPart>();
		whole.collectParts(random, all);
		all.forEach(one -> output.add(new Less(one, isWanted)));
	}

	@Override
	public TextureAtlasSprite particleIcon() {
		return whole.particleIcon();
	}

	/** The same for a part of it. */
	private record Less(BlockModelPart all, Predicate<BakedQuad> isWanted) implements BlockModelPart {
		@Override
		public List<BakedQuad> getQuads(Direction direction) {
			return all.getQuads(direction).stream().filter(isWanted).toList();
		}

		@Override
		public boolean useAmbientOcclusion() {
			return all.useAmbientOcclusion();
		}

		@Override
		public TextureAtlasSprite particleIcon() {
			return all.particleIcon();
		}
	}
}
