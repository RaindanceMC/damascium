package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.platform.GlStateManager;
import java.nio.ByteBuffer;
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
import net.minecraft.world.level.block.AzaleaBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.GrowingPlantBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.MushroomBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.SeaPickleBlock;
import net.minecraft.world.level.block.SugarCaneBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.WaterlilyBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL12C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.system.MemoryUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * What each texture of a block belongs to, as a small picture of the atlas. Shaders find out with it what they are drawing, so the terrain
 * does not have to say so and can stay as it is when somebody turns the wind on. The numbers are those in sway.glsl and terrain.vsh.
 */
final class SpriteKinds {
	private static final Logger LOG = LoggerFactory.getLogger("Damascium");

	static final int NOTHING = 0;
	static final int PLANT = 1;
	static final int UPPER_HALF = 2;
	static final int LEAVES = 3;
	static final int WATER = 4;

	/** A larger picture would mean that a texture sits at an odd place. */
	private static final int MOST_CELLS = 1 << 22;

	private final int texture;
	/** By layer: what moves in there, one bit per kind. */
	private final int[] inLayer = new int[Layer.COUNT];
	/** Where the middle of still water is in the atlas. */
	final float waterU;
	final float waterV;

	/** Where a texture lies in the atlas, in pixels. */
	record Patch(int x, int y, int width, int height, int kind) {}

	SpriteKinds() {
		var patches = new HashSet<Patch>();
		for (var state : Block.BLOCK_STATE_REGISTRY) {
			int kind = of(state);
			if (kind == NOTHING || state.getRenderShape() != RenderShape.MODEL) {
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
		patches.add(patch(still, WATER));
		patches.add(patch(ModelBakery.WATER_FLOW.sprite(), WATER));
		patches.add(patch(ModelBakery.WATER_OVERLAY.sprite(), WATER));
		// A sprite knows its share of the atlas, not the size of that
		int width = Math.round(still.contents().width() / (still.getU1() - still.getU0()));
		int height = Math.round(still.contents().height() / (still.getV1() - still.getV0()));
		texture = store(patches, width, height);
	}

	/** Only what stands in the ground or hangs in the air. Mushrooms, sea pickles and azaleas are too stiff. */
	static int of(BlockState state) {
		var block = state.getBlock();
		if (block instanceof LeavesBlock || block instanceof VineBlock || block instanceof GrowingPlantBlock
				|| block instanceof SugarCaneBlock) {
			return LEAVES;
		}
		if (!(block instanceof BushBlock) || block instanceof MushroomBlock || block instanceof SeaPickleBlock
				|| block instanceof AzaleaBlock || block instanceof WaterlilyBlock) {
			return NOTHING;
		}
		boolean isUpper = block instanceof DoublePlantBlock && state.getValue(DoublePlantBlock.HALF) == DoubleBlockHalf.UPPER;
		return isUpper ? UPPER_HALF : PLANT;
	}

	private static void addAll(BlockState state, int kind, Collection<Patch> patches) {
		var model = Minecraft.getInstance().getBlockRenderer().getBlockModel(state);
		var random = RandomSource.create(0);
		for (int side = 0; side <= Direction.values().length; side++) {
			var direction = side == Direction.values().length ? null : Direction.from3DDataValue(side);
			for (var quad : model.getQuads(state, direction, random)) {
				patches.add(patch(quad.getSprite(), kind));
			}
		}
	}

	private static Patch patch(TextureAtlasSprite sprite, int kind) {
		return new Patch(sprite.getX(), sprite.getY(), sprite.contents().width(), sprite.contents().height(), kind);
	}

	private static int store(Collection<Patch> patches, int width, int height) {
		int cell = cell(patches, width, height);
		var pixels = MemoryUtil.memCalloc((width / cell) * (height / cell));
		paint(patches, cell, width / cell, pixels);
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

	/** @return how many pixels are one, so that every patch begins and ends with one */
	static int cell(Collection<Patch> patches, int width, int height) {
		int cell = gcd(width, height);
		for (var patch : patches) {
			cell = gcd(gcd(gcd(gcd(cell, patch.x), patch.y), patch.width), patch.height);
		}
		while ((long) (width / cell) * (height / cell) > MOST_CELLS) {
			cell *= 2;
		}
		return cell;
	}

	private static int gcd(int a, int b) {
		return b == 0 ? a : gcd(b, a % b);
	}

	/** What two kinds share stays as it is. */
	static void paint(Collection<Patch> patches, int cell, int rowLength, ByteBuffer pixels) {
		for (int round = 0; round < 2; round++) {
			for (var patch : patches) {
				for (int y = patch.y / cell; y < (patch.y + patch.height) / cell; y++) {
					for (int x = patch.x / cell; x < (patch.x + patch.width) / cell; x++) {
						int at = y * rowLength + x;
						boolean isShared = round == 1 && pixels.get(at) != patch.kind;
						pixels.put(at, (byte) (isShared ? NOTHING : patch.kind));
					}
				}
			}
		}
	}

	boolean has(int layer, int kind) {
		return (inLayer[layer] >> kind & 1) != 0;
	}

	void show(int unit) {
		BufferTexture.show(unit, GL11C.GL_TEXTURE_2D, texture);
	}

	void delete() {
		GL11C.glDeleteTextures(texture);
	}
}
