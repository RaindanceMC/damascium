package de.raindancer118.damascium.shading;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import de.raindancer118.damascium.batch.Batches;
import de.raindancer118.damascium.batch.Batching;
import it.unimi.dsi.fastutil.objects.Object2ObjectLinkedOpenHashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import net.minecraft.SharedConstants;
import net.minecraft.client.model.CowModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.LivingEntity;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class EntityReplayTest {
	private static final int VERTEX = 36;
	private static List<RenderType> types;
	private static ModelPart cow;
	private FakePack pack;
	private EntityReplay replay;

	/** Draws the same again and again. */
	private record Animal(long seed) {
		void draw(PoseStack pose, MultiBufferSource buffers) {
			var random = new Random(seed);
			VertexConsumer before = null;
			for (int i = random.nextInt(8); i >= 0; i--) {
				if (random.nextInt(4) == 0) {
					VertexMarks.item(random.nextInt(3));
				}
				var type = types.get(random.nextInt(types.size()));
				var buffer = buffers.getBuffer(type);
				for (int quad = random.nextInt(4); quad > 0; quad--) {
					quad(random, buffer);
					// Things with a glint write to two at once
					if (before != null && random.nextBoolean()) {
						quad(random, before);
					}
				}
				if (type == types.get(0)) {
					cow.render(pose, buffer, random.nextInt(), random.nextInt());
				}
				before = buffer;
			}
			VertexMarks.item(0);
		}

		private static void quad(Random random, VertexConsumer to) {
			for (int i = 0; i < 4; i++) {
				to.addVertex(random.nextFloat(), random.nextFloat(), random.nextFloat()).setColor(random.nextInt())
						.setUv(random.nextFloat(), 0).setOverlay(random.nextInt())
						.setLight(random.nextInt()).setNormal(random.nextFloat(), 1, 0);
			}
		}
	}

	/** One finished builder. */
	private record Drawn(RenderType type, byte[] vertices, List<VertexMarks.Run> runs) {}

	@BeforeAll
	static void start() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		cow = CowModel.createBodyLayer().bakeRoot();
		types = List.of(RenderType.entityCutoutNoCull(texture("a")), RenderType.entitySolid(texture("b")),
				RenderType.entityTranslucent(texture("c")), RenderType.text(texture("d")), RenderType.leash(),
				RenderType.armorEntityGlint(), RenderType.eyes(texture("e")));
	}

	private static ResourceLocation texture(String name) {
		return ResourceLocation.withDefaultNamespace(name);
	}

	@BeforeEach
	void open() {
		pack = new FakePack();
		Batches.isPlain = true;
		replay = new EntityReplay();
	}

	@AfterEach
	void close() {
		replay.delete();
		Batches.isPlain = false;
		pack.close();
	}

	private static MultiBufferSource.BufferSource buffers() {
		var own = new Object2ObjectLinkedOpenHashMap<RenderType, ByteBufferBuilder>();
		own.put(RenderType.armorEntityGlint(), new ByteBufferBuilder(256));
		var buffers = MultiBufferSource.immediateWithBuffers(own, new ByteBufferBuilder(256));
		((Batching) buffers).damascium$begin();
		return buffers;
	}

	/**
	 * Does everything but the drawing.
	 * @return what would be drawn, in its order
	 */
	private static List<Drawn> finish(MultiBufferSource.BufferSource buffers) {
		var all = new ArrayList<Drawn>();
		var batches = Reach.into(buffers, "damascium$batches");
		for (var batch : (List<?>) Reach.into(batches, "batches")) {
			add(all, (RenderType) Reach.into(batch, "type"), (BufferBuilder) Reach.into(batch, "builder"));
		}
		Reach.call(batches, "clear");
		var own = (Map<?, ?>) Reach.into(buffers, "startedBuilders");
		own.forEach((type, builder) -> add(all, (RenderType) type, (BufferBuilder) builder));
		own.clear();
		return all;
	}

	private static void add(List<Drawn> all, RenderType type, BufferBuilder builder) {
		try (var mesh = builder.build()) {
			var bytes = new byte[mesh == null ? 0 : mesh.vertexBuffer().remaining()];
			if (mesh != null) {
				mesh.vertexBuffer().get(bytes);
				// The last byte of a vertex belongs to nothing, Minecraft leaves in it what was there
				for (int i = VERTEX - 1; i < bytes.length && type.format() == DefaultVertexFormat.NEW_ENTITY; i += VERTEX) {
					bytes[i] = 0;
				}
			}
			all.add(new Drawn(type, bytes, mesh == null ? List.of() : ((Marked) (Object) mesh).damascium$runs()));
		}
	}

	@Test
	void repeatsWhatTheEntityDraws() {
		var random = new Random(118);
		var buffers = buffers();
		var direct = buffers();
		int repeats = 0;
		for (int round = 0; round < 300; round++) {
			var animals = new ArrayList<Animal>();
			for (int i = 1 + random.nextInt(12); i > 0; i--) {
				animals.add(new Animal(random.nextLong()));
			}
			replay.begin(buffers);
			for (int i = 0; i < animals.size(); i++) {
				if (random.nextInt(4) > 0) {
					VertexMarks.entity(i % 3);
					((Batching) buffers).damascium$next();
					animals.get(i).draw(new PoseStack(), replay.record(animals.get(i), i, 0, 0, 0, 0, 0));
					assertTrue(replay.finish());
				}
			}
			finish(buffers);
			for (int i = 0; i < animals.size(); i++) {
				if (random.nextInt(4) > 0) {
					VertexMarks.entity(i % 3);
					((Batching) buffers).damascium$next();
					if (replay.repeat(animals.get(i), i, 0, 0, 0, 0, 0, buffers)) {
						repeats++;
					} else {
						animals.get(i).draw(new PoseStack(), buffers);
					}
					((Batching) direct).damascium$next();
					animals.get(i).draw(new PoseStack(), direct);
				}
			}
			compare(finish(direct), finish(buffers));
		}
		assertTrue(repeats > 500);
	}

	private static void compare(List<Drawn> expected, List<Drawn> actual) {
		assertEquals(expected.stream().map(Drawn::type).toList(), actual.stream().map(Drawn::type).toList());
		for (int i = 0; i < expected.size(); i++) {
			assertArrayEquals(expected.get(i).vertices, actual.get(i).vertices);
			assertEquals(expected.get(i).runs, actual.get(i).runs);
		}
	}

	@Test
	void onlyRepeatsTheSame() {
		var animal = new Animal(5);
		var buffers = buffers();
		replay.begin(buffers);
		animal.draw(new PoseStack(), replay.record(animal, 1, 2, 3, 4, 5, 6));
		assertTrue(replay.finish());
		finish(buffers);
		assertFalse(replay.repeat(new Animal(6), 1, 2, 3, 4, 5, 6, buffers));
		assertFalse(replay.repeat(animal, Math.nextUp(1.0), 2, 3, 4, 5, 6, buffers));
		assertFalse(replay.repeat(animal, 1, 2, 3.5, 4, 5, 6, buffers));
		assertFalse(replay.repeat(animal, 1, 2, 3, 4.5F, 5, 6, buffers));
		assertFalse(replay.repeat(animal, 1, 2, 3, 4, 5.5F, 6, buffers));
		assertFalse(replay.repeat(animal, 1, 2, 3, 4, 5, 7, buffers));
		assertTrue(replay.repeat(animal, 1, 2, 3, 4, 5, 6, buffers));
		replay.forget();
		assertFalse(replay.repeat(animal, 1, 2, 3, 4, 5, 6, buffers));
	}

	@Test
	void whatComesNextSaysAgainWhatItIs() {
		var type = types.get(1);
		var random = new Random(7);
		var buffers = buffers();
		var animal = new Animal(5);
		replay.begin(buffers);
		VertexMarks.entity(1);
		Animal.quad(random, replay.record(animal, 0, 0, 0, 0, 0, 0).getBuffer(type));
		assertTrue(replay.finish());
		finish(buffers);
		VertexMarks.entity(2);
		Animal.quad(random, buffers.getBuffer(type));
		assertTrue(replay.repeat(animal, 0, 0, 0, 0, 0, 0, buffers));
		Animal.quad(random, buffers.getBuffer(type));
		var stage = VertexMarks.stage;
		assertEquals(List.of(new VertexMarks.Run(0, 2, 0, 0, stage), new VertexMarks.Run(4, 1, 0, 0, stage),
				new VertexMarks.Run(8, 2, 0, 0, stage)), finish(buffers).getFirst().runs);
	}

	@Test
	void leavesOutWhatCannotBeCopied() {
		var buffers = buffers();
		replay.begin(buffers);
		var animal = new Animal(5);
		var to = replay.record(animal, 1, 2, 3, 4, 5, 6);
		to.getBuffer(RenderType.lines()).addVertex(0, 0, 0).setColor(0).setNormal(0, 1, 0);
		assertFalse(replay.finish());

		to = replay.record(animal, 1, 2, 3, 4, 5, 6);
		((BufferBuilder) to.getBuffer(types.get(1))).build();
		assertFalse(replay.finish());

		animal.draw(new PoseStack(), replay.record(animal, 1, 2, 3, 4, 5, 6));
		replay.spoil();
		assertFalse(replay.finish());
		assertFalse(replay.repeat(animal, 1, 2, 3, 4, 5, 6, buffers));

		animal.draw(new PoseStack(), replay.record(animal, 1, 2, 3, 4, 5, 6));
		assertTrue(replay.finish());
	}

	static class Strange extends HumanoidModel<LivingEntity> {
		Strange(ModelPart root) {
			super(root);
		}
	}

	@Test
	void onlyTrustsWhatItKnows() {
		assertTrue(EntityReplay.isMinecrafts(CowModel.class));
		assertTrue(EntityReplay.isMinecrafts(ModelPart.class));
		assertFalse(EntityReplay.isMinecrafts(Strange.class));
	}
}
