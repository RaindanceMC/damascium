package de.raindancer118.damascium.horizon;

import com.mojang.blaze3d.platform.NativeImage;
import de.raindancer118.damascium.engine.FarFaces;
import de.raindancer118.damascium.engine.FarTextures;
import de.raindancer118.damascium.mixin.SpriteContentsAccessor;
import de.raindancer118.damascium.platform.Additions;
import it.unimi.dsi.fastutil.ints.IntList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReferenceArray;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockColors;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.util.RandomSource;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.slf4j.LoggerFactory;

/**
 * What the blocks of Minecraft and of all mods become far away, see docs/proof/horizon.md, 1 and 5. Looks at each state when it is asked for
 * it first. Good for one set of textures, and for several threads.
 */
final class Substances implements ChunkScan.Meaning, TileTint.Source {
	/** How much of a block that is filled its texture has to cover. */
	private static final double LEAST_COVERED = 0.5;
	private static final int SIDES = 6;
	/** What a top loses if all blocks around it are higher. Of the four that each corner looks at, three lose four fifths. */
	private static final float DARKEST = 0.75F * 0.8F;
	/** Of a side, with room for rounding. */
	private static final float ALL = 0.99F;
	private static final int WHITE = -1;
	/** Of a texture that is not tinted. */
	private static final int NO_TINT = -1;

	/**
	 * @param look the state that stands for this one and all that look the same
	 * @param textures by side, their numbers in {@link FarTextures}
	 * @param tint which of the {@link #resolvers}, or {@link #NO_TINT}
	 * @param fixedTint the color for all biomes, if there is none
	 */
	private record Kind(Substance substance, int look, int material, List<SideColor> sides, List<Integer> textures, int tint,
			int fixedTint) {
		boolean looksLike(Kind other) {
			return substance == other.substance && material == other.material && tint == other.tint && fixedTint == other.fixedTint
					&& sides.equals(other.sides) && textures.equals(other.textures);
		}

		Kind withLook(int look) {
			return new Kind(substance, look, material, sides, textures, tint, fixedTint);
		}
	}

	private static final Kind NOTHING = new Kind(Substance.NOTHING, 0, 0, Collections.nCopies(SIDES, SideColor.NONE),
			Collections.nCopies(SIDES, 0), NO_TINT, WHITE);

	private final AtomicReferenceArray<Kind> kinds = new AtomicReferenceArray<>(Block.BLOCK_STATE_REGISTRY.size());
	/** Which of the colors of a biome blocks ask for. */
	private final List<ColorResolver> resolvers = new CopyOnWriteArrayList<>();
	private final BlockModelShaper models = Minecraft.getInstance().getBlockRenderer().getBlockModelShaper();
	private final BlockColors colors = Minecraft.getInstance().getBlockColors();
	private final TextureAtlas atlas = Minecraft.getInstance().getModelManager().getAtlas(InventoryMenu.BLOCK_ATLAS);
	private final TextureAtlasSprite missing = atlas.getSprite(MissingTextureAtlasSprite.getLocation());
	private final Registry<Biome> biomes;
	/** How much light each side sends back, for each {@link Run#shade}. */
	private final float[][] shades;

	/**
	 * @param shades by side, as {@link BlockAndTintGetter#getShade} says
	 * @param hasSmoothLight whether corners are darker, which the player can turn off
	 */
	Substances(Registry<Biome> biomes, float[] shades, boolean hasSmoothLight) {
		this.biomes = biomes;
		this.shades = new float[SIDES][Run.MOST_SHADE + 1];
		float darkest = hasSmoothLight ? DARKEST : 0;
		for (int side = 0; side < SIDES; side++) {
			for (int shade = 0; shade <= Run.MOST_SHADE; shade++) {
				this.shades[side][shade] = TextureMean.light(shades[side] * (1 - darkest * shade / Run.MOST_SHADE));
			}
		}
	}

	@Override
	public Substance substance(int state) {
		return kind(state).substance;
	}

	@Override
	public int look(int state) {
		return kind(state).look;
	}

	@Override
	public int cover(int state) {
		return Covers.number(kind(state).look);
	}

	@Override
	public int color(int kind, int biome, double x, double z) {
		var known = biomes.byId(biome);
		return known == null ? WHITE : resolvers.get(kind).getColor(known, x, z);
	}

	/** What the runs of one tile after the other look like. Not for several threads at once. */
	final class Looks implements TileMesher.Looks {
		private final TileTint tints = new TileTint(Substances.this);

		/** See {@link TileTint#open}. */
		void open(long tile, Columns columns, Columns[] neighbours, int radius) {
			tints.open(tile, columns, neighbours, radius);
		}

		@Override
		public int color(long run, int column, int side, int shade) {
			var kind = kind(run, side);
			var color = kind.sides.get(side);
			int tint = !color.isTinted() ? WHITE : kind.tint == NO_TINT ? kind.fixedTint : tints.color(kind.tint, column);
			int alpha = Run.isClear(run) ? Math.round(255 * color.coverage()) : 255;
			return alpha << 24 | color.color(tint, shades[side][shade]);
		}

		@Override
		public int material(long run, int side) {
			return kind(run, side).material;
		}

		@Override
		public int texture(long run, int side) {
			return kind(run, side).textures.get(side);
		}

		private Kind kind(long run, int side) {
			int cover = side == FarFaces.UP ? Run.cover(run) : 0;
			return Substances.this.kind(cover == 0 ? Run.look(run) : Covers.state(cover));
		}
	}

	private Kind kind(int id) {
		var kind = kinds.get(id);
		if (kind == null) {
			kind = findSafely(id);
			kinds.set(id, kind);
		}
		return kind;
	}

	/** Blocks of other mods may expect more of a world than there is here. */
	private Kind findSafely(int id) {
		try {
			return find(id);
		} catch (RuntimeException failure) {
			if (atlas.getSprite(MissingTextureAtlasSprite.getLocation()) != missing) {
				// Others are there by now, and the caller gets them soon
				throw failure;
			}
			LoggerFactory.getLogger("Damascium").warn("Far away, {} is left out", Block.BLOCK_STATE_REGISTRY.byId(id), failure);
			return NOTHING;
		}
	}

	private Kind find(int id) {
		var state = Block.BLOCK_STATE_REGISTRY.byId(id);
		if (state == null || state.isAir()) {
			return NOTHING;
		}
		var fluid = state.getFluidState();
		var own = state.getBlock() instanceof LiquidBlock || state.getRenderShape() == RenderShape.INVISIBLE ? NOTHING : block(state, id);
		boolean isUnderWater = own.substance == Substance.NOTHING || own.substance == Substance.COVER;
		if (!fluid.isEmpty() && isUnderWater) {
			return liquid(fluid);
		}
		int usual = Block.BLOCK_STATE_REGISTRY.getId(state.getBlock().defaultBlockState());
		return usual != id && own.looksLike(kind(usual)) ? own.withLook(usual) : own;
	}

	/** All heights of a liquid look like a whole block of it. */
	private Kind liquid(FluidState fluid) {
		var state = BlockShapes.whole(fluid);
		var layer = ItemBlockRenderTypes.getRenderLayer(state.getFluidState());
		boolean blends = layer == RenderType.translucent();
		var part = Part.all(models.getParticleIcon(state));
		var mean = part.mean(layer);
		var sides = new SideColor[SIDES];
		Arrays.fill(sides, SideColor.NONE.with(mean, 1, true));
		var textures = new int[SIDES];
		Arrays.fill(textures, part.number(mean));
		return tinted(blends ? Substance.CLEAR : Substance.SOLID, state, Block.getId(state), sides, textures, 0);
	}

	private Kind block(BlockState state, int id) {
		var model = models.getBlockModel(state);
		var layer = Additions.layer(state, model);
		var sides = new SideColor[SIDES];
		Arrays.fill(sides, SideColor.NONE);
		var textures = new int[SIDES];
		int tintIndex = state.getRenderShape() == RenderShape.MODEL ? addQuads(state, model, layer, sides, textures) : NO_TINT;
		var particle = SideColor.NONE.with(Part.all(model.getParticleIcon()).mean(RenderType.solid()), 1, false);
		if (Arrays.stream(sides).allMatch(side -> side.coverage() == 0)) {
			// Something else draws it, like chests
			Arrays.fill(sides, particle);
		}
		// Even nothing has a color, because a server may see more in it, see BlockShapes
		var substance = substance(state, layer, sides);
		for (int side = 0; side < SIDES; side++) {
			sides[side] = sides[side].coverage() == 0 ? particle : sides[side];
		}
		return tinted(substance, state, id, sides, textures, tintIndex);
	}

	private static Substance substance(BlockState state, RenderType layer, SideColor[] sides) {
		var shape = state.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
		if (shape.isEmpty()) {
			return Substance.NOTHING;
		}
		boolean isFilled = BlockShapes.volume(shape) >= BlockShapes.LEAST_FILLED;
		if (isFilled && layer == RenderType.translucent()) {
			return Substance.CLEAR;
		}
		boolean isPlant = !state.canOcclude() && state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty();
		if (isFilled && !isPlant && Arrays.stream(sides).mapToDouble(SideColor::coverage).average().orElse(0) >= LEAST_COVERED) {
			return Substance.SOLID;
		}
		if (sides[FarFaces.UP].coverage() == 0) {
			// Fields are seen from above as well, although nothing in them looks up
			sides[FarFaces.UP] = sides[FarFaces.NORTH];
		}
		var box = shape.bounds();
		boolean isOnFloor = box.minY <= 0;
		return isOnFloor && box.getXsize() * box.getZsize() * sides[FarFaces.UP].coverage() >= LEAST_COVERED
				? Substance.COVER
				: Substance.NOTHING;
	}

	private Kind tinted(Substance substance, BlockState state, int id, SideColor[] sides, int[] textures, int tintIndex) {
		int tint = NO_TINT;
		int fixed = WHITE;
		if (tintIndex != NO_TINT) {
			var world = new Questions();
			fixed = colors.getColor(state, world, BlockPos.ZERO, tintIndex);
			if (world.asked != null) {
				tint = resolver(world.asked);
				fixed = tint == NO_TINT ? colors.getColor(state, null, null, tintIndex) : WHITE;
			}
		}
		return new Kind(substance, id, FarMaterial.of(state), List.of(sides), IntList.of(textures), tint, fixed);
	}

	private synchronized int resolver(ColorResolver asked) {
		int known = resolvers.indexOf(asked);
		if (known >= 0 || resolvers.size() == TileTint.KINDS) {
			return known;
		}
		resolvers.add(asked);
		return resolvers.size() - 1;
	}

	/**
	 * @param sides gets everything that looks there
	 * @param textures gets the lowest one that covers all of a side
	 * @return which tint the model wants, or {@link #NO_TINT}
	 */
	private static int addQuads(BlockState state, BakedModel model, RenderType layer, SideColor[] sides, int[] textures) {
		var random = RandomSource.create();
		int tint = NO_TINT;
		for (int side = 0; side <= SIDES; side++) {
			random.setSeed(state.getSeed(BlockPos.ZERO));
			for (var quad : model.getQuads(state, side == SIDES ? null : Direction.from3DDataValue(side), random)) {
				int facing = quad.getDirection().get3DDataValue();
				var part = Part.of(quad);
				var mean = part.mean(layer);
				float area = area(quad.getVertices());
				sides[facing] = sides[facing].with(mean, area, quad.isTinted());
				if (textures[facing] == 0 && area > ALL && part.isAll()) {
					textures[facing] = part.number(mean);
				}
				tint = quad.isTinted() && tint == NO_TINT ? quad.getTintIndex() : tint;
			}
		}
		return tint;
	}

	// Corners of a quad: 8 numbers each, first the place, then the color and where it is in the texture

	private static final int CORNER = 8;
	private static final int U = 4;
	private static final int V = 5;

	private static float area(int[] corners) {
		var first = new float[3];
		var second = new float[3];
		for (int axis = 0; axis < 3; axis++) {
			float from = Float.intBitsToFloat(corners[axis]);
			first[axis] = Float.intBitsToFloat(corners[CORNER + axis]) - from;
			second[axis] = Float.intBitsToFloat(corners[3 * CORNER + axis]) - from;
		}
		float x = first[1] * second[2] - first[2] * second[1];
		float y = first[2] * second[0] - first[0] * second[2];
		float z = first[0] * second[1] - first[1] * second[0];
		return (float) Math.sqrt(x * x + y * y + z * z);
	}

	/** Of a texture, in texels. */
	private record Part(TextureAtlasSprite sprite, int fromX, int fromY, int toX, int toY) {
		static Part all(TextureAtlasSprite sprite) {
			return new Part(sprite, 0, 0, sprite.contents().width(), sprite.contents().height());
		}

		static Part of(BakedQuad quad) {
			var sprite = quad.getSprite();
			var corners = quad.getVertices();
			float lowU = 1;
			float highU = 0;
			float lowV = 1;
			float highV = 0;
			for (int corner = 0; corner < 4; corner++) {
				float u = Float.intBitsToFloat(corners[corner * CORNER + U]);
				float v = Float.intBitsToFloat(corners[corner * CORNER + V]);
				lowU = Math.min(lowU, u);
				highU = Math.max(highU, u);
				lowV = Math.min(lowV, v);
				highV = Math.max(highV, v);
			}
			int width = sprite.contents().width();
			int height = sprite.contents().height();
			float overU = width / (sprite.getU1() - sprite.getU0());
			float overV = height / (sprite.getV1() - sprite.getV0());
			int fromX = Math.clamp(Math.round((lowU - sprite.getU0()) * overU), 0, width - 1);
			int fromY = Math.clamp(Math.round((lowV - sprite.getV0()) * overV), 0, height - 1);
			int toX = Math.clamp(Math.round((highU - sprite.getU0()) * overU), fromX + 1, width);
			int toY = Math.clamp(Math.round((highV - sprite.getV0()) * overV), fromY + 1, height);
			return new Part(sprite, fromX, fromY, toX, toY);
		}

		boolean isAll() {
			return equals(all(sprite));
		}

		/** Of a texture that moves, the first picture stands for all. */
		TextureMean mean(RenderType layer) {
			var image = ((SpriteContentsAccessor) sprite.contents()).damascium$image();
			// The layer for blocks without holes does not look at alpha
			int certain = layer == RenderType.solid() || image.format() != NativeImage.Format.RGBA ? 0xFF000000 : 0;
			return TextureMean.of((x, y) -> image.getPixelRGBA(x, y) | certain, fromX, fromY, toX, toY, layer == RenderType.translucent());
		}

		/** @return see {@link FarTextures} */
		int number(TextureMean mean) {
			return FarTextures.number(sprite, TextureMean.number(mean.red()) / 255F, TextureMean.number(mean.green()) / 255F,
					TextureMean.number(mean.blue()) / 255F, mean.coverage());
		}
	}
}
