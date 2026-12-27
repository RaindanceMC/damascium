package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.platform.GlStateManager;
import java.util.Collection;
import java.util.HashSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL12C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.system.MemoryUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** The {@link KindMap} of the atlas that is in use, on the graphics card. */
final class SpriteKinds {
	private static final Logger LOG = LoggerFactory.getLogger("Damascium");

	private final int texture;
	/** By layer: what moves in there, one bit per kind. */
	private final int[] inLayer = new int[Layer.COUNT];
	/** Where the middle of still water is in the atlas. */
	final float waterU;
	final float waterV;

	SpriteKinds() {
		var patches = new HashSet<KindMap.Patch>();
		for (var state : Block.BLOCK_STATE_REGISTRY) {
			int kind = KindMap.of(state);
			if (kind == KindMap.NOTHING || state.getRenderShape() != RenderShape.MODEL) {
				continue;
			}
			inLayer[Layer.of(ItemBlockRenderTypes.getChunkRenderType(state))] |= 1 << kind;
			try {
				addAll(state, kind, patches);
			} catch (RuntimeException broken) {
				// The model of another mod may only work in a world. Then this plant stands still
				LOG.debug("Does not know the textures of {}", state, broken);
			}
		}
		var atlas = Minecraft.getInstance().getModelManager().getAtlas(TextureAtlas.LOCATION_BLOCKS);
		var still = atlas.getSprite(ResourceLocation.withDefaultNamespace("block/water_still"));
		waterU = (still.getU0() + still.getU1()) / 2;
		waterV = (still.getV0() + still.getV1()) / 2;
		patches.add(patch(still, KindMap.WATER));
		patches.add(patch(ModelBakery.WATER_FLOW.sprite(), KindMap.WATER));
		patches.add(patch(ModelBakery.WATER_OVERLAY.sprite(), KindMap.WATER));
		// A sprite knows its share of the atlas, not the size of that
		int width = Math.round(still.contents().width() / (still.getU1() - still.getU0()));
		int height = Math.round(still.contents().height() / (still.getV1() - still.getV0()));
		texture = store(patches, width, height);
	}

	private static void addAll(BlockState state, int kind, Collection<KindMap.Patch> patches) {
		var model = Minecraft.getInstance().getBlockRenderer().getBlockModel(state);
		var random = RandomSource.create(0);
		for (int side = 0; side <= Direction.values().length; side++) {
			var direction = side == Direction.values().length ? null : Direction.from3DDataValue(side);
			for (var quad : model.getQuads(state, direction, random)) {
				patches.add(patch(quad.getSprite(), kind));
			}
		}
	}

	private static KindMap.Patch patch(TextureAtlasSprite sprite, int kind) {
		return new KindMap.Patch(sprite.getX(), sprite.getY(), sprite.contents().width(), sprite.contents().height(), kind);
	}

	private static int store(Collection<KindMap.Patch> patches, int width, int height) {
		int cell = KindMap.cell(patches, width, height);
		var pixels = MemoryUtil.memCalloc((width / cell) * (height / cell));
		KindMap.paint(patches, cell, width / cell, pixels);
		int texture = GL11C.glGenTextures();
		// Minecraft remembers which texture is bound, so it has to hear of this one
		GlStateManager._bindTexture(texture);
		GlStateManager._pixelStore(GL11C.GL_UNPACK_ALIGNMENT, 1);
		GlStateManager._pixelStore(GL11C.GL_UNPACK_ROW_LENGTH, 0);
		GlStateManager._pixelStore(GL11C.GL_UNPACK_SKIP_ROWS, 0);
		GlStateManager._pixelStore(GL11C.GL_UNPACK_SKIP_PIXELS, 0);
		GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_MIN_FILTER, GL11C.GL_NEAREST);
		GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_MAG_FILTER, GL11C.GL_NEAREST);
		GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL12C.GL_TEXTURE_MAX_LEVEL, 0);
		GL11C.glTexImage2D(GL11C.GL_TEXTURE_2D, 0, GL30C.GL_R8UI, width / cell, height / cell, 0, GL30C.GL_RED_INTEGER,
				GL11C.GL_UNSIGNED_BYTE, pixels);
		GlStateManager._pixelStore(GL11C.GL_UNPACK_ALIGNMENT, 4);
		GlStateManager._bindTexture(0);
		MemoryUtil.memFree(pixels);
		return texture;
	}

	/** @return what moves in a layer, one bit per kind */
	int in(int layer) {
		return inLayer[layer];
	}

	void show(int unit) {
		BufferTexture.show(unit, GL11C.GL_TEXTURE_2D, texture);
	}

	void delete() {
		GL11C.glDeleteTextures(texture);
	}
}
