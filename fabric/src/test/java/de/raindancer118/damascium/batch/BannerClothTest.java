package de.raindancer118.damascium.batch;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import it.unimi.dsi.fastutil.floats.FloatArrayList;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.stream.IntStream;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.blockentity.BannerRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.AtlasSet;
import net.minecraft.client.resources.model.ModelManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BannerBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.WallBannerBlock;
import net.minecraft.world.level.block.entity.BannerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.joml.Quaternionf;
import org.lwjgl.system.MemoryUtil;
import sun.misc.Unsafe;

class BannerClothTest {
	private static final int CLOTH_VERTICES = 24;
	private static BannerRenderer renderer;
	private static ModelPart.Cube cloth;
	private static ClientLevel level;
	private static ClientLevel.ClientLevelData time;

	/** Places and normals of everything drawn to it. */
	private static final class Seen implements VertexConsumer {
		private final FloatArrayList numbers = new FloatArrayList();

		private Seen add(float x, float y, float z) {
			numbers.addElements(numbers.size(), new float[] {x, y, z});
			return this;
		}

		@Override
		public VertexConsumer addVertex(float x, float y, float z) {
			return add(x, y, z);
		}

		@Override
		public VertexConsumer setColor(int red, int green, int blue, int alpha) {
			return this;
		}

		@Override
		public VertexConsumer setUv(float u, float v) {
			return this;
		}

		@Override
		public VertexConsumer setUv1(int u, int v) {
			return this;
		}

		@Override
		public VertexConsumer setUv2(int u, int v) {
			return this;
		}

		@Override
		public VertexConsumer setNormal(float x, float y, float z) {
			return add(x, y, z);
		}

		float[] last(int vertices) {
			return numbers.subList(numbers.size() - 6 * vertices, numbers.size()).toFloatArray();
		}
	}

	private static <T> T bare(Class<T> type) throws ReflectiveOperationException {
		var field = Unsafe.class.getDeclaredField("theUnsafe");
		field.setAccessible(true);
		return type.cast(((Unsafe) field.get(null)).allocateInstance(type));
	}

	private static void set(Class<?> type, Object of, String name, Object value) throws ReflectiveOperationException {
		Field field = type.getDeclaredField(name);
		field.setAccessible(true);
		field.set(of, value);
	}

	/** A game that only knows the textures of banners. */
	@BeforeAll
	static void start() throws ReflectiveOperationException {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		var atlas = bare(TextureAtlas.class);
		set(TextureAtlas.class, atlas, "texturesByName", Map.of());
		set(TextureAtlas.class, atlas, "missingSprite", bare(TextureAtlasSprite.class));
		var entry = Class.forName(AtlasSet.class.getName() + "$AtlasEntry").getDeclaredConstructors()[0];
		entry.setAccessible(true);
		var atlases = bare(AtlasSet.class);
		set(AtlasSet.class, atlases, "atlases",
				Map.of(Sheets.BANNER_SHEET, entry.newInstance(atlas, ResourceLocation.withDefaultNamespace("banner_patterns"))));
		var models = bare(ModelManager.class);
		set(ModelManager.class, models, "atlases", atlases);
		var game = bare(Minecraft.class);
		set(Minecraft.class, game, "modelManager", models);
		set(Minecraft.class, null, "instance", game);

		level = bare(ClientLevel.class);
		time = new ClientLevel.ClientLevelData(Difficulty.NORMAL, false, false);
		set(Level.class, level, "levelData", time);
		var shapes = new EntityModelSet();
		shapes.onResourceManagerReload(ResourceManager.Empty.INSTANCE);
		renderer = new BannerRenderer(new BlockEntityRendererProvider.Context(null, null, null, null, shapes, null));
		var cubes = new ArrayList<ModelPart.Cube>();
		BannerRenderer.createBodyLayer().bakeRoot().getChild("flag").visit(new PoseStack(), (pose, path, index, cube) -> cubes.add(cube));
		assertEquals(1, cubes.size());
		cloth = cubes.getFirst();
	}

	@AfterAll
	static void end() throws ReflectiveOperationException {
		set(Minecraft.class, null, "instance", null);
	}

	private static List<BlockState> states() {
		var all = new ArrayList<BlockState>();
		BannerBlock.ROTATION.getPossibleValues()
				.forEach(turn -> all.add(Blocks.RED_BANNER.defaultBlockState().setValue(BannerBlock.ROTATION, turn)));
		Direction.Plane.HORIZONTAL
				.forEach(side -> all.add(Blocks.BLUE_WALL_BANNER.defaultBlockState().setValue(WallBannerBlock.FACING, side)));
		return all;
	}

	@Test
	void wavesLikeMinecraftsBanners() {
		var random = new Random(20);
		for (var state : states()) {
			for (int tick = 0; tick < 100; tick++) {
				var pos = new BlockPos(random.nextInt(60_000_000) - 30_000_000, random.nextInt(384) - 64,
						random.nextInt(60_000_000) - 30_000_000);
				var banner = new BannerBlockEntity(pos, state);
				banner.setLevel(level);
				time.setGameTime(random.nextInt(1 << 20) * 100L + tick);
				float partialTick = random.nextInt(4) == 0 ? 0 : random.nextFloat();
				var seen = new HashMap<RenderType, Seen>();
				renderer.render(banner, partialTick, new PoseStack(), type -> seen.computeIfAbsent(type, none -> new Seen()), 0, 0);
				assertEquals(2, seen.size(), "the bare cloth and one colour");
				var ours = new Seen();
				cloth.compile(
						BannerCloth.turnedPose(BannerCloth.hangingPose(state), BannerCloth.angle(pos, time.getGameTime(), partialTick)),
						ours,
						0, 0, -1);
				for (var theirs : seen.values()) {
					assertArrayEquals(theirs.last(CLOTH_VERTICES), ours.last(CLOTH_VERTICES));
				}
			}
		}
	}

	/** A part is only known by its bits, and there are two kinds of zero. */
	@Test
	void theShorterTurnHasTheSameBits() {
		for (var state : states()) {
			for (float turn = -0.08F; turn < 0; turn += 0.0001F) {
				var theirs = new PoseStack();
				theirs.mulPose(BannerCloth.hangingPose(state).pose());
				theirs.last().normal().set(BannerCloth.hangingPose(state).normal());
				theirs.mulPose(new Quaternionf().rotationZYX(0, 0, turn));
				assertArrayEquals(bits(theirs.last()), bits(BannerCloth.turnedPose(BannerCloth.hangingPose(state), turn)));
			}
		}
	}

	private static int[] bits(PoseStack.Pose pose) {
		float[] numbers = new float[25];
		pose.pose().get(numbers);
		pose.normal().get(numbers, 16);
		return IntStream.range(0, 25).map(i -> Float.floatToRawIntBits(numbers[i])).toArray();
	}

	/** Parts whose pose is that of a cloth at this moment, or nearly. */
	private static int[] parts(BlockState state, float... turns) {
		int[] parts = new int[turns.length * VertexPulling.PART_INTS];
		long pose = MemoryUtil.nmemAllocChecked(4L * VertexPulling.POSE_INTS);
		for (int i = 0; i < turns.length; i++) {
			PartBatch.writePose(BannerCloth.turnedPose(BannerCloth.hangingPose(state), turns[i]), pose);
			MemoryUtil.memIntBuffer(pose, VertexPulling.POSE_INTS).get(parts, i * VertexPulling.PART_INTS, VertexPulling.POSE_INTS);
			parts[i * VertexPulling.PART_INTS + VertexPulling.POSE_INTS] = 118 + i;
		}
		MemoryUtil.nmemFree(pose);
		return parts;
	}

	private static Recording.Strip strip(boolean isPattern, int vertices, int... parts) {
		return new Recording.Strip(null, isPattern, parts, new int[0], new int[0], vertices);
	}

	@Test
	void onlyTheClothMoves() {
		var state = states().get(5);
		var poleAndCloth = strip(false, 0, parts(state, 0.5F, -0.03F));
		var patterns = strip(true, 0, parts(state, -0.03F, -0.03F));
		var found = BannerCloth.find(new Recording.Strip[] {poleAndCloth, patterns}, state, -0.03F);
		assertNotNull(found);
		found.wave(-0.01F);
		assertArrayEquals(parts(state, 0.5F, -0.01F), poleAndCloth.parts());
		assertArrayEquals(parts(state, -0.01F, -0.01F), patterns.parts());
	}

	@Test
	void whatItDoesNotUnderstandIsNotRepeated() {
		var state = states().getFirst();
		float turn = -0.03F;
		var bare = strip(false, 0, parts(state, turn));
		assertNotNull(BannerCloth.find(new Recording.Strip[] {bare}, state, turn));
		assertNull(BannerCloth.find(new Recording.Strip[] {strip(false, 0, parts(state, Math.nextUp(turn) + 0.001F))}, state, turn),
				"nothing moves like a cloth");
		assertNull(BannerCloth.find(new Recording.Strip[] {bare, strip(true, 0, parts(state, turn, 0.2F))}, state, turn),
				"a pattern beside its cloth");
		assertNull(BannerCloth.find(new Recording.Strip[] {strip(true, 0, parts(state, turn))}, state, turn), "patterns without a cloth");
		assertNull(BannerCloth.find(new Recording.Strip[] {bare, strip(false, 4)}, state, turn), "vertices");
	}
}
