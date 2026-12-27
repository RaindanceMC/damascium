package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.platform.NativeImage;
import de.raindancer118.damascium.Game;
import de.raindancer118.damascium.Version;
import de.raindancer118.damascium.looks.BlockLooks;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.data.AtlasIds;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Vector3f;

/**
 * The looks of blocks for somebody who only wants to know what is left of them far away. Good for one set of textures, and for several
 * threads.
 */
public final class FarModels {
	private static final int SIDES = 6;

	/** What a texel that is not opaque does. */
	public enum Alpha {
		/** Nothing, it is drawn like the others. */
		IGNORED,
		HOLES,
		BLENDS
	}

	/**
	 * One quad of a block.
	 *
	 * @param normal as long as the quad is large
	 * @param lowU and the others where it is in the textures of all blocks
	 * @param side that it belongs to, as Minecraft numbers them
	 * @param tint which color of its block it gets, -1 for none
	 * @param isShaded whether it is darker on some sides of the block than on others
	 */
	public record Face(TextureAtlasSprite sprite, Vector3f normal, float lowU, float lowV, float highU, float highV, int side, int tint,
			boolean isShaded, Alpha alpha) {}

	private final BlockModels models = BlockModels.current(Minecraft.getInstance().options);
	private final TextureAtlasSprite missing = missing();

	/** @return whether nobody has loaded others since. The textures come first, and the models some time later */
	public boolean areCurrent() {
		return missing() == missing && BlockModels.current(Minecraft.getInstance().options).blocks() == models.blocks();
	}

	/** @return null for a moment while the game exchanges all textures */
	private static TextureAtlasSprite missing() {
		try {
			return Minecraft.getInstance().getAtlasManager().getAtlasOrThrow(AtlasIds.BLOCKS)
					.getSprite(MissingTextureAtlasSprite.getLocation());
		} catch (IllegalStateException exchanging) {
			return null;
		}
	}

	/** The texture of the pieces that fly around when the block breaks. */
	public TextureAtlasSprite pieces(BlockState state) {
		return models.pieces(state);
	}

	/** @param state a block of the liquid */
	public Alpha liquid(BlockState state) {
		return alpha(models.liquidLayer(state));
	}

	private static Alpha alpha(int layer) {
		return switch (layer) {
			case Layer.SOLID -> Alpha.IGNORED;
			case Layer.CUTOUT -> Alpha.HOLES;
			default -> Alpha.BLENDS;
		};
	}

	/** @return all quads as they are at the origin, those that a neighbour can cover first */
	public List<Face> faces(BlockState state) {
		var parts = new ArrayList<BlockStateModelPart>();
		BlockLooks.plain(state, models.model(state)).collectParts(RandomSource.create(state.getSeed(BlockPos.ZERO)), parts);
		int layer = models.layer(state);
		var faces = new ArrayList<Face>();
		for (int side = 0; side <= SIDES; side++) {
			for (var part : parts) {
				for (var quad : part.getQuads(side == SIDES ? null : Direction.from3DDataValue(side))) {
					faces.add(face(quad, layer == Layer.OWN ? BlockModels.layer(quad) : layer));
				}
			}
		}
		return faces;
	}

	private static Face face(BakedQuad quad, int layer) {
		var from = new Vector3f(quad.position(0));
		var normal = new Vector3f(quad.position(1)).sub(from).cross(new Vector3f(quad.position(3)).sub(from));
		float lowU = 1;
		float highU = 0;
		float lowV = 1;
		float highV = 0;
		for (int corner = 0; corner < 4; corner++) {
			float u = UVPair.unpackU(quad.packedUV(corner));
			float v = UVPair.unpackV(quad.packedUV(corner));
			lowU = Math.min(lowU, u);
			highU = Math.max(highU, u);
			lowV = Math.min(lowV, v);
			highV = Math.max(highV, v);
		}
		return new Face(BlockModels.sprite(quad), normal, lowU, lowV, highU, highV, quad.direction().get3DDataValue(),
				BlockModels.tint(quad),
				Version.brightAs(quad) != Direction.UP, alpha(layer));
	}

	/** @param level gets asked for the colors of the biome */
	public int tint(BlockState state, int index, BlockAndTintGetter level) {
		return models.tints(state).at(index, level, BlockPos.ZERO);
	}

	/** @return the color without any world */
	public int tint(BlockState state, int index) {
		return models.plainTint(state, index);
	}

	/** @return the color in the first picture of a texture, red in the lowest byte */
	public static int texel(TextureAtlasSprite sprite, int x, int y) {
		var image = sprite.contents().byMipLevel[0];
		return Game.pixel(image, x, y) | (image.format() == NativeImage.Format.RGBA ? 0 : 0xFF000000);
	}
}
