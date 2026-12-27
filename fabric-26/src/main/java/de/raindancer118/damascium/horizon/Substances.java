package de.raindancer118.damascium.horizon;

import com.mojang.blaze3d.systems.RenderSystem;
import de.raindancer118.damascium.engine.FarFaces;
import de.raindancer118.damascium.engine.FarModels;
import de.raindancer118.damascium.engine.FarModels.Alpha;
import de.raindancer118.damascium.engine.FarModels.Face;
import de.raindancer118.damascium.engine.FarTextures;
import it.unimi.dsi.fastutil.ints.IntList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReferenceArray;
import java.util.concurrent.locks.LockSupport;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.joml.Vector3f;
import org.slf4j.LoggerFactory;

/**
 * What the blocks of Minecraft and of all mods become far away, see docs/proof/horizon.md, 1 and 5. Looks at each state when it is asked
 * for it first. Good for one set of textures, and for several threads.
 */
final class Substances implements ChunkScan.Meaning, TileTint.Source {
	/** How much of a block that is filled its texture has to cover. */
	private static final double LEAST_COVERED = 0.5;
	private static final int SIDES = 6;
	/** What a top loses if all blocks around it are higher. Of the four that each corner looks at, three lose four fifths. */
	private static final float DARKEST = 0.75F * 0.8F;
	/** Of a side, with room for rounding. */
	private static final float ALL = 0.99F;
	/** The leaves of bamboo are a bit smaller. */
	private static final float NEARLY_ALL = 0.85F;
	// Of what looks up or down, and of what goes along both axes
	private static final float FLAT = 0.7F;
	private static final float ASLANT = 0.38F;
	private static final int WHITE = -1;
	/** Of a texture that is not tinted. */
	private static final int NO_TINT = -1;
	/** Longer than the game takes to exchange all textures. */
	private static final long REPLACING_NANOS = 20_000_000;

	/**
	 * @param look the state that stands for this one and all that look the same
	 * @param textures by side, their numbers in {@link FarTextures}
	 * @param tint which of the {@link #resolvers}, or {@link #NO_TINT}
	 * @param fixedTint the color for all biomes, if there is none
	 * @param plant null for none
	 */
	private record Kind(Substance substance, int look, int material, List<SideColor> sides, List<Integer> textures, int tint,
			int fixedTint, Plant plant) {
		boolean looksLike(Kind other) {
			return substance == other.substance && material == other.material && tint == other.tint && fixedTint == other.fixedTint
					&& sides.equals(other.sides) && textures.equals(other.textures);
		}

		Kind withLook(int look) {
			return new Kind(substance, look, material, sides, textures, tint, fixedTint, plant);
		}

		Kind withPlant(Plant plant) {
			return new Kind(substance, look, material, sides, textures, tint, fixedTint, plant);
		}
	}

	/**
	 * What stands in a block without filling it, like grass or kelp.
	 *
	 * @param look the state that stands for this one and all that look the same
	 * @param sheets see {@link TileMesher.Looks#sheets}
	 */
	private record Plant(int look, int sheets, int texture, SideColor color, int tint, int fixedTint) {
		Plant withLook(int look) {
			return new Plant(look, sheets, texture, color, tint, fixedTint);
		}
	}

	private static final Kind NOTHING = new Kind(Substance.NOTHING, 0, 0, Collections.nCopies(SIDES, SideColor.NONE),
			Collections.nCopies(SIDES, 0), NO_TINT, WHITE, null);

	private final AtomicReferenceArray<Kind> kinds = new AtomicReferenceArray<>(Block.BLOCK_STATE_REGISTRY.size());
	/** Which of the colors of a biome blocks ask for. */
	private final List<ColorResolver> resolvers = new CopyOnWriteArrayList<>();
	private final FarModels models = new FarModels();
	private final Registry<Biome> biomes;
	/** How much light each side sends back, for each {@link Run#shade}. */
	private final float[][] shades;
	private final boolean isSmooth;

	/**
	 * @param shades by side, as the dimension says
	 * @param hasSmoothLight whether corners are darker, which the player can turn off
	 */
	Substances(Registry<Biome> biomes, float[] shades, boolean hasSmoothLight) {
		this.biomes = biomes;
		isSmooth = hasSmoothLight;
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
	public int plant(int state) {
		var plant = kind(state).plant;
		return plant == null ? 0 : plant.look;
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
			int tint = tint(color, kind.tint, kind.fixedTint, column);
			int alpha = Run.isClear(run) ? Math.round(255 * color.coverage()) : 255;
			return alpha << 24 | color.color(tint, shades[side][shade]);
		}

		private int tint(SideColor color, int tint, int fixed, int column) {
			return !color.isTinted() ? WHITE : tint == NO_TINT ? fixed : tints.color(tint, column);
		}

		@Override
		public boolean isSmooth() {
			return isSmooth;
		}

		@Override
		public int sheets(long plant) {
			var known = plant(plant);
			return known == null ? 0 : known.sheets;
		}

		@Override
		public int plantColor(long plant, int column) {
			var known = plant(plant);
			return 0xFF << 24 | known.color.color(tint(known.color, known.tint, known.fixedTint, column), 1);
		}

		@Override
		public int plantTexture(long plant) {
			return plant(plant).texture;
		}

		private Plant plant(long run) {
			return Substances.this.kind(Run.look(run)).plant;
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
			if (isOutdated()) {
				// The caller gets the new ones soon
				throw failure;
			}
			LoggerFactory.getLogger("Damascium").warn("Far away, {} is left out", Block.BLOCK_STATE_REGISTRY.byId(id), failure);
			return NOTHING;
		}
	}

	/** @return whether the game has other textures by now. It throws the old ones away a moment before it has the new ones */
	private boolean isOutdated() {
		if (!RenderSystem.isOnRenderThread()) {
			LockSupport.parkNanos(REPLACING_NANOS);
		}
		return !models.areCurrent();
	}

	private Kind find(int id) {
		var state = Block.BLOCK_STATE_REGISTRY.byId(id);
		if (state == null || state.isAir()) {
			return NOTHING;
		}
		var fluid = state.getFluidState();
		var own = state.getBlock() instanceof LiquidBlock || state.getRenderShape() == RenderShape.INVISIBLE ? NOTHING : block(state, id);
		int usual = Block.BLOCK_STATE_REGISTRY.getId(state.getBlock().defaultBlockState());
		if (usual != id && own.plant != null && own.plant.withLook(usual).equals(kind(usual).plant)) {
			own = own.withPlant(own.plant.withLook(usual));
		}
		boolean isUnderWater = own.substance == Substance.NOTHING || own.substance == Substance.COVER;
		if (!fluid.isEmpty() && isUnderWater) {
			return liquid(fluid).withPlant(own.plant);
		}
		return usual != id && own.looksLike(kind(usual)) ? own.withLook(usual) : own;
	}

	/** All heights of a liquid look like a whole block of it. */
	private Kind liquid(FluidState fluid) {
		var state = BlockShapes.whole(fluid);
		var alpha = models.liquid(state);
		var part = Part.all(models.pieces(state));
		var mean = part.mean(alpha);
		var sides = new SideColor[SIDES];
		Arrays.fill(sides, SideColor.NONE.with(mean, 1, true));
		var textures = new int[SIDES];
		Arrays.fill(textures, part.number(state, mean));
		return tinted(alpha == Alpha.BLENDS ? Substance.CLEAR : Substance.SOLID, state, Block.getId(state), sides, textures, 0);
	}

	private Kind block(BlockState state, int id) {
		var faces = state.getRenderShape() == RenderShape.MODEL ? models.faces(state) : List.<Face>of();
		var sides = new SideColor[SIDES];
		Arrays.fill(sides, SideColor.NONE);
		var textures = new int[SIDES];
		int tintIndex = add(state, faces, sides, textures);
		var particle = SideColor.NONE.with(Part.all(models.pieces(state)).mean(Alpha.IGNORED), 1, false);
		if (Arrays.stream(sides).allMatch(side -> side.coverage() == 0)) {
			// Something else draws it, like chests
			Arrays.fill(sides, particle);
		}
		// Even nothing has a color, because a server may see more in it, see BlockShapes
		var substance = substance(state, faces.stream().anyMatch(face -> face.alpha() == Alpha.BLENDS), sides);
		for (int side = 0; side < SIDES; side++) {
			sides[side] = sides[side].coverage() == 0 ? particle : sides[side];
		}
		var kind = tinted(substance, state, id, sides, textures, tintIndex);
		return substance == Substance.NOTHING ? kind.withPlant(plant(kind, state, faces)) : kind;
	}

	/** @return null if no face stands upright, is about as large as a block and has the same light from all sides, as plants have */
	private static Plant plant(Kind kind, BlockState state, List<Face> faces) {
		int sheets = 0;
		float largest = 0;
		var color = SideColor.NONE;
		int texture = 0;
		for (var face : faces) {
			float area = face.normal().length();
			int sheet = area < NEARLY_ALL ? 0 : sheets(new Vector3f(face.normal()).div(area));
			var part = Part.of(face);
			if (sheet == 0 || face.isShaded() || !part.isAll()) {
				continue;
			}
			sheets |= sheet;
			if (area > largest) {
				largest = area;
				var mean = part.mean(face.alpha());
				color = SideColor.NONE.with(mean, 1, face.tint() != NO_TINT);
				texture = part.number(state, mean);
			}
		}
		return texture == 0 ? null : new Plant(kind.look, sheets, texture, color, kind.tint, kind.fixedTint);
	}

	/** Two that cross each other along both diagonals become two along the axes. */
	private static int sheets(Vector3f normal) {
		if (Math.abs(normal.y) > FLAT) {
			return 0;
		}
		return (Math.abs(normal.z) > ASLANT ? TileMesher.Looks.ALONG_X : 0) | (Math.abs(normal.x) > ASLANT ? TileMesher.Looks.ALONG_Z : 0);
	}

	private static Substance substance(BlockState state, boolean blends, SideColor[] sides) {
		var shape = state.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
		if (shape.isEmpty()) {
			return Substance.NOTHING;
		}
		boolean isFilled = BlockShapes.volume(shape) >= BlockShapes.LEAST_FILLED;
		if (isFilled && blends) {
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
			fixed = models.tint(state, tintIndex, world);
			if (world.asked != null) {
				tint = resolver(world.asked);
				fixed = tint == NO_TINT ? models.tint(state, tintIndex) : WHITE;
			}
		}
		return new Kind(substance, id, FarMaterial.of(state), List.of(sides), IntList.of(textures), tint, fixed, null);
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
	private static int add(BlockState state, List<Face> faces, SideColor[] sides, int[] textures) {
		int tint = NO_TINT;
		for (var face : faces) {
			var part = Part.of(face);
			var mean = part.mean(face.alpha());
			float area = face.normal().length();
			int side = face.side();
			sides[side] = sides[side].with(mean, area, face.tint() != NO_TINT);
			if (textures[side] == 0 && area > ALL && part.isAll()) {
				textures[side] = part.number(state, mean);
			}
			tint = tint == NO_TINT ? face.tint() : tint;
		}
		return tint;
	}

	/** Of a texture, in texels. */
	private record Part(TextureAtlasSprite sprite, int fromX, int fromY, int toX, int toY) {
		static Part all(TextureAtlasSprite sprite) {
			return new Part(sprite, 0, 0, sprite.contents().width(), sprite.contents().height());
		}

		static Part of(Face face) {
			var sprite = face.sprite();
			int width = sprite.contents().width();
			int height = sprite.contents().height();
			float overU = width / (sprite.getU1() - sprite.getU0());
			float overV = height / (sprite.getV1() - sprite.getV0());
			int fromX = Math.clamp(Math.round((face.lowU() - sprite.getU0()) * overU), 0, width - 1);
			int fromY = Math.clamp(Math.round((face.lowV() - sprite.getV0()) * overV), 0, height - 1);
			int toX = Math.clamp(Math.round((face.highU() - sprite.getU0()) * overU), fromX + 1, width);
			int toY = Math.clamp(Math.round((face.highV() - sprite.getV0()) * overV), fromY + 1, height);
			return new Part(sprite, fromX, fromY, toX, toY);
		}

		boolean isAll() {
			return equals(all(sprite));
		}

		/** Of a texture that moves, the first picture stands for all. */
		TextureMean mean(Alpha alpha) {
			int certain = alpha == Alpha.IGNORED ? 0xFF000000 : 0;
			return TextureMean.of((x, y) -> FarModels.texel(sprite, x, y) | certain, fromX, fromY, toX, toY, alpha == Alpha.BLENDS);
		}

		/** @return see {@link FarTextures} */
		int number(BlockState state, TextureMean mean) {
			return FarTextures.number(sprite, state, TextureMean.number(mean.red()) / 255F, TextureMean.number(mean.green()) / 255F,
					TextureMean.number(mean.blue()) / 255F, mean.coverage());
		}
	}
}
