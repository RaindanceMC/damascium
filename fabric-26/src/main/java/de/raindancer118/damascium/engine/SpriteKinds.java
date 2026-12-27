package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import org.lwjgl.system.MemoryUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** The {@link KindMap} of the atlas that is in use, on the graphics card. */
final class SpriteKinds implements AutoCloseable {
	private static final Logger LOG = LoggerFactory.getLogger("Damascium");

	/** Four bytes to a number, see kinds.glsl. */
	final GpuBuffer buffer;
	final int width;
	final int height;
	private final int atlasWidth;
	private final int atlasHeight;
	/** By layer: what moves in there, one bit per kind. */
	private final int[] inLayer = new int[Layer.COUNT];
	/** Where the middle of still water is in the atlas. */
	final float waterU;
	final float waterV;

	SpriteKinds(BlockModels models) {
		var water = models.water();
		var still = water.getFirst();
		waterU = (still.getU0() + still.getU1()) / 2;
		waterV = (still.getV0() + still.getV1()) / 2;
		// A sprite knows its share of the atlas, not the size of that
		atlasWidth = Math.round(still.contents().width() / (still.getU1() - still.getU0()));
		atlasHeight = Math.round(still.contents().height() / (still.getV1() - still.getV0()));
		var patches = new HashSet<KindMap.Patch>();
		var parts = new ArrayList<BlockStateModelPart>();
		for (var state : Block.BLOCK_STATE_REGISTRY) {
			int kind = KindMap.of(state);
			if (kind != KindMap.NOTHING && state.getRenderShape() == RenderShape.MODEL) {
				parts.clear();
				try {
					models.model(state).collectParts(RandomSource.create(0), parts);
					addAll(models, state, kind, parts, patches);
				} catch (RuntimeException broken) {
					// The model of another mod may only work in a world. Then this plant stands still
					LOG.debug("Does not know the textures of {}", state, broken);
				}
			}
		}
		for (var sprite : water) {
			patches.add(patch(sprite, KindMap.WATER));
		}
		int cell = KindMap.cell(patches, atlasWidth, atlasHeight);
		width = atlasWidth / cell;
		height = atlasHeight / cell;
		var pixels = MemoryUtil.memCalloc((width * height + 3) / 4 * 4);
		KindMap.paint(patches, cell, width, pixels);
		buffer = RenderSystem.getDevice().createBuffer(() -> "Damascium kinds", GpuBuffer.USAGE_UNIFORM_TEXEL_BUFFER, pixels);
		MemoryUtil.memFree(pixels);
	}

	private void addAll(BlockModels models, BlockState state, int kind, Collection<BlockStateModelPart> parts,
			Collection<KindMap.Patch> patches) {
		int layer = models.layer(state);
		for (var part : parts) {
			for (int side = 0; side <= Direction.values().length; side++) {
				var direction = side == Direction.values().length ? null : Direction.from3DDataValue(side);
				for (var quad : part.getQuads(direction)) {
					inLayer[layer == Layer.OWN ? BlockModels.layer(quad) : layer] |= 1 << kind;
					patches.add(patch(BlockModels.sprite(quad), kind));
				}
			}
		}
	}

	/** Without the margin that a sprite may have in the atlas, and which only its texture coordinates know. */
	private KindMap.Patch patch(TextureAtlasSprite sprite, int kind) {
		return new KindMap.Patch(Math.round(sprite.getU0() * atlasWidth), Math.round(sprite.getV0() * atlasHeight),
				sprite.contents().width(), sprite.contents().height(), kind);
	}

	/** @return what moves in a layer, one bit per kind */
	int in(int layer) {
		return inLayer[layer];
	}

	@Override
	public void close() {
		buffer.close();
	}
}
