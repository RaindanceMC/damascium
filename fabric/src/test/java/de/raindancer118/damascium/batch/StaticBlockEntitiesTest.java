package de.raindancer118.damascium.batch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import de.raindancer118.damascium.shading.FakePack;
import de.raindancer118.damascium.shading.Marked;
import de.raindancer118.damascium.shading.VertexMarks;
import java.lang.invoke.MethodHandles;
import java.util.List;
import java.util.Map;
import java.util.Random;
import net.minecraft.SharedConstants;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.SkullBlockRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SkullBlock;
import net.minecraft.world.level.block.entity.LidBlockEntity;
import net.minecraft.world.level.block.entity.SkullBlockEntity;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

/** With heads, whose renderer does not need a running game. */
class StaticBlockEntitiesTest {
	private static final int VERTEX = 36;
	private static Block[] heads;
	private static SkullBlockRenderer renderer;

	/** What the level's buffers do between the first and the last block entity. */
	record Collecting(Batches batches) implements Batching {
		@Override
		public void damascium$begin() {}

		@Override
		public void damascium$next() {
			batches.next();
		}

		@Override
		public boolean damascium$collects() {
			return true;
		}

		@Override
		public PartSink damascium$sink(RenderType type, boolean solid) {
			return batches.sink(type, solid);
		}

		@Override
		public void damascium$end() {}
	}

	@BeforeAll
	static void start() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		heads = new Block[] {Blocks.SKELETON_SKULL, Blocks.CREEPER_HEAD, Blocks.ZOMBIE_HEAD, Blocks.WITHER_SKELETON_SKULL};
		renderer = renderer(new EntityModelSet());
	}

	private static SkullBlockRenderer renderer(EntityModelSet models) {
		models.onResourceManagerReload(ResourceManager.Empty.INSTANCE);
		return new SkullBlockRenderer(new BlockEntityRendererProvider.Context(null, null, null, null, models, null));
	}

	@BeforeEach
	void plain() {
		Batches.isPlain = true;
	}

	@AfterEach
	void usual() {
		Batches.isPlain = false;
		StaticBlockEntities.invalidate();
		ModdedParts.present = false;
	}

	private static SkullBlockEntity head(Random random) {
		var state = heads[random.nextInt(heads.length)].defaultBlockState().setValue(SkullBlock.ROTATION, random.nextInt(16));
		return new SkullBlockEntity(BlockPos.ZERO, state);
	}

	private static PoseStack at(Random random) {
		var pose = new PoseStack();
		pose.translate(random.nextDouble() * 128 - 64, random.nextDouble() * 128 - 64, random.nextDouble() * 128 - 64);
		return pose;
	}

	private static RenderType type(SkullBlockEntity head) {
		return SkullBlockRenderer.getRenderType(((SkullBlock) head.getBlockState().getBlock()).getType(), null);
	}

	/** Every vertex of a pack comes from here, so none may be different, and each has to know its block. */
	@Test
	void repeatsForAPackWhatMinecraftWrites() {
		var random = new Random(118);
		try (var pack = new FakePack()) {
			var ours = new Batches();
			var theirs = new Batches();
			for (int round = 0; round < 500; round++) {
				var head = head(random);
				int count = 1 + random.nextInt(4);
				for (int i = 0; i < count; i++) {
					var pose = at(random);
					int light = random.nextInt(4) << 4;
					pack.draws(0, 1 + i % 2);
					ours.next();
					assertTrue(StaticBlockEntities.draw(renderer, head, 0.5F, pose, new Collecting(ours), light, 0));
					theirs.next();
					renderer.render(head, 0.5F, pose, theirs::getBuffer, light, 0);
				}
				try (var repeated = mesh(ours, head); var drawn = mesh(theirs, head)) {
					compare(drawn, repeated);
				}
				ours.clear();
				theirs.clear();
			}
		}
	}

	private static MeshData mesh(Batches batches, SkullBlockEntity head) {
		return ((BufferBuilder) batches.getBuffer(type(head))).buildOrThrow();
	}

	private static List<VertexMarks.Run> runs(MeshData mesh) {
		return ((Marked) (Object) mesh).damascium$runs();
	}

	private static void compare(MeshData drawn, MeshData repeated) {
		assertEquals(drawn.drawState(), repeated.drawState());
		assertEquals(runs(drawn), runs(repeated));
		var expected = drawn.vertexBuffer();
		var actual = repeated.vertexBuffer();
		for (int vertex = 0; vertex < expected.limit(); vertex += VERTEX) {
			for (int i = 0; i < 12; i += 4) {
				assertEquals(expected.getFloat(vertex + i), actual.getFloat(vertex + i), 0x1p-16);
			}
			for (int i = 12; i < VERTEX - 1; i++) {
				assertEquals(expected.get(vertex + i), actual.get(vertex + i));
			}
		}
	}

	@Test
	void theShortWayDrawsTheSame() {
		var random = new Random(119);
		var camera = new Vec3(3.3, -7.1, 20.7);
		var place = new PoseStack();
		place.translate(-camera.x, -camera.y, -camera.z);
		for (int round = 0; round < 200; round++) {
			var head = head(random);
			var ours = new Batches();
			var theirs = new Batches();
			assertFalse(StaticBlockEntities.repeatUnchanged(head, camera, 0.5F, new Collecting(ours)), "never seen");
			assertTrue(StaticBlockEntities.draw(renderer, head, 0.5F, place, new Collecting(theirs), 0x50, 0));
			assertTrue(StaticBlockEntities.repeatUnchanged(head, camera, 0.7F, new Collecting(ours)));
			try (var repeated = mesh(ours, head); var drawn = mesh(theirs, head)) {
				compare(drawn, repeated);
			}
		}
	}

	@Test
	void whateverMayChangeABlockEndsTheShortWay() {
		var head = head(new Random(2));
		var to = new Collecting(new Batches());
		var changes = List.<Runnable>of(() -> StaticBlockEntities.beginFrame(1, 0, false),
				() -> StaticBlockEntities.beginFrame(1, 1, false), () -> {
					TaskCounter.count++;
					StaticBlockEntities.beginFrame(1, 1, false);
				}, () -> StaticBlockEntities.beginFrame(1, 1, true), () -> StaticBlockEntities.beginFrame(1, 1, true),
				StaticBlockEntities::invalidate);
		for (var change : changes) {
			assertTrue(StaticBlockEntities.draw(renderer, head, 0, new PoseStack(), to, 0, 0));
			assertTrue(StaticBlockEntities.repeatUnchanged(head, Vec3.ZERO, 0, to));
			change.run();
			assertFalse(StaticBlockEntities.repeatUnchanged(head, Vec3.ZERO, 0, to));
		}
		assertTrue(StaticBlockEntities.draw(renderer, head, 0, new PoseStack(), to, 0, 0));
		StaticBlockEntities.beginFrame(1, 1, false);
		assertTrue(StaticBlockEntities.repeatUnchanged(head, Vec3.ZERO, 0, to), "a frame alone changes nothing");
	}

	/** Parts are final until a mod opens them, as others.accesswidener does here. */
	private static void stranger() throws ReflectiveOperationException {
		var parent = Type.getInternalName(ModelPart.class);
		var writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
		writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC, Type.getInternalName(StaticBlockEntitiesTest.class) + "$Stranger", null, parent,
				null);
		var made = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "(Ljava/util/List;Ljava/util/Map;)V", null, null);
		for (int i = 0; i < 3; i++) {
			made.visitVarInsn(Opcodes.ALOAD, i);
		}
		made.visitMethodInsn(Opcodes.INVOKESPECIAL, parent, "<init>", "(Ljava/util/List;Ljava/util/Map;)V", false);
		made.visitInsn(Opcodes.RETURN);
		made.visitMaxs(0, 0);
		MethodHandles.lookup().defineClass(writer.toByteArray()).getConstructor(List.class, Map.class).newInstance(List.of(), Map.of());
	}

	/** Mods with animated models have parts of their own. Some of them never call anything of ours when they are drawn. */
	@Test
	void modelsOfOthersAreDrawnEveryTime() throws ReflectiveOperationException {
		var head = head(new Random(5));
		var to = new Collecting(new Batches());
		assertTrue(StaticBlockEntities.draw(renderer, head, 0, new PoseStack(), to, 0, 0));
		assertTrue(StaticBlockEntities.repeatUnchanged(head, Vec3.ZERO, 0, to));
		stranger();
		assertFalse(StaticBlockEntities.repeatUnchanged(head, Vec3.ZERO, 0, to));
		assertFalse(StaticBlockEntities.draw(renderer, head, 0, new PoseStack(), to, 0, 0));
	}

	@Test
	void fromFarAwayNothingIsDrawn() {
		var head = head(new Random(3));
		var batches = new Batches();
		assertTrue(StaticBlockEntities.draw(renderer, head, 0, new PoseStack(), new Collecting(new Batches()), 0, 0));
		assertTrue(StaticBlockEntities.repeatUnchanged(head, new Vec3(65, 0, 0), 0, new Collecting(batches)));
		assertTrue(batches.isEmpty());
	}

	/** Closed at this very moment is not enough, the next frame of the same tick does not look again. */
	@Test
	void aLidThatMovesIsNotClosed() {
		assertTrue(BlockEntityLooks.isClosed((LidBlockEntity) partialTick -> 0));
		assertFalse(BlockEntityLooks.isClosed((LidBlockEntity) partialTick -> 0.1F * partialTick));
		assertFalse(BlockEntityLooks.isClosed((LidBlockEntity) partialTick -> 0.1F * (1 - partialTick)));
		assertFalse(BlockEntityLooks.isClosed(head(new Random(4))));
	}

	/** Parts and vertices are not the same tape. */
	@Test
	void aTapeOfAnotherKindIsNotPlayed() {
		var head = head(new Random(1));
		assertTrue(StaticBlockEntities.draw(renderer, head, 0, new PoseStack(), new Collecting(new Batches()), 0, 0));
		var holder = (Recording.Holder) head;
		var known = holder.damascium$recording();
		var parts = new Recording.Strip(type(head), false, new int[VertexPulling.PART_INTS], new int[2], new int[0], 0);
		holder.damascium$setRecording(
				new Recording(known.renderer(), known.look(), new Recording.Strip[] {parts}, null, known.generation()));
		assertFalse(StaticBlockEntities.draw(renderer, head, 0, new PoseStack(), new Collecting(new Batches()), 0, 0));
	}

	/** Charged creepers, withers and breezes make a new type in every frame. */
	@Test
	void typesOfOneFrameAreForgotten() {
		var batches = new Batches();
		var texture = ResourceLocation.withDefaultNamespace("textures/entity/creeper/creeper_armor.png");
		for (int frame = 0; frame < 3 * Batches.MAX_KNOWN_TYPES; frame++) {
			batches.getBuffer(RenderType.energySwirl(texture, frame, 0));
			batches.record();
			assertTrue(batches.knownTypeCount() <= Batches.MAX_KNOWN_TYPES + 1);
		}
	}
}
