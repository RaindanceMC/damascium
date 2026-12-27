package de.raindancer118.damascium;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonArray;
import com.google.gson.JsonParser;
import de.raindancer118.damascium.mixin.Choice;
import de.raindancer118.damascium.platform.Platform;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.behavior.Behavior;
import net.minecraft.world.entity.ai.behavior.BehaviorControl;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.level.BlockCollisions;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.CollisionGetter;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.Strategy;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.storage.RegionFileVersion;
import net.minecraft.world.level.lighting.ChunkSkyLightSources;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.scores.Scoreboard;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;

/** The mod loader puts our mixins into Minecraft's classes as it does in the game, and an injection that finds no place throws. */
class MixinsTest {
	private static final LevelHeightAccessor HEIGHT = LevelHeightAccessor.create(0, 32);

	@BeforeAll
	static void minecraft() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	static List<String> mixins() throws IOException {
		var all = new ArrayList<String>();
		// Some versions have more
		for (var name : List.of("/damascium.mixins.json", "/damascium.older.mixins.json")) {
			var found = MixinsTest.class.getResourceAsStream(name);
			if (found == null) {
				continue;
			}
			try (var file = new InputStreamReader(found)) {
				var config = JsonParser.parseReader(file).getAsJsonObject();
				var inThis = config.has("mixins") ? config.getAsJsonArray("mixins") : new JsonArray();
				inThis.addAll(config.getAsJsonArray("client"));
				for (var mixin : inThis) {
					// Not all of them fit NeoForge
					if (!Choice.isDoneByOthers(mixin.getAsString(), Platform::isLoaded)) {
						all.add(config.get("package").getAsString() + "." + mixin.getAsString());
					}
				}
			}
		}
		return all;
	}

	private static ClassNode read(String mixin) throws IOException {
		try (var file = MixinsTest.class.getResourceAsStream("/" + mixin.replace('.', '/') + ".class")) {
			var read = new ClassNode();
			new ClassReader(file).accept(read, ClassReader.SKIP_CODE);
			return read;
		}
	}

	private static List<String> targets(ClassNode mixin) {
		for (AnnotationNode note : mixin.invisibleAnnotations) {
			if (note.desc.endsWith("/Mixin;")) {
				// Classes nobody else may see are only named
				return ((List<?>) note.values.get(1)).stream()
						.map(target -> target instanceof Type type ? type.getClassName() : (String) target).toList();
			}
		}
		throw new AssertionError(mixin.name + " is no mixin");
	}

	@ParameterizedTest
	@MethodSource("mixins")
	void isInMinecraft(String mixin) throws Exception {
		var read = read(mixin);
		// Some only make sure that the class gets looked at
		boolean brings = read.methods.stream().anyMatch(method -> !method.name.startsWith("<"));
		for (var target : targets(read)) {
			assertTrue(!brings | Stream.of(Class.forName(target).getDeclaredMethods()).anyMatch(method -> {
				var merged = method.getAnnotation(org.spongepowered.asm.mixin.transformer.meta.MixinMerged.class);
				return merged != null && merged.mixin().equals(mixin);
			}), "nothing from " + mixin + " in " + target);
		}
	}

	@Test
	void isLoadedAsAMod() {
		assertTrue(Platform.isLoaded("damascium"));
	}

	@Test
	void nobodyElseIsInTheWay() {
		assertTrue(ForeignMixins.isChanged(String.class, "length"));
		assertFalse(ForeignMixins.isChanged(Entity.class, "damascium$collect"));
	}

	/** One chunk with a stone at 3, 5, 7 and water at 8, 5, 7. */
	private record World(ProtoChunk chunk) implements CollisionGetter {
		static World create() {
			var sections = new LevelChunkSection[2];
			for (int i = 0; i < 2; i++) {
				var states = new PalettedContainer<>(Blocks.AIR.defaultBlockState(),
						Strategy.createForBlockStates(Block.BLOCK_STATE_REGISTRY));
				if (i == 0) {
					states.getAndSetUnchecked(3, 5, 7, Blocks.STONE.defaultBlockState());
					states.getAndSetUnchecked(8, 5, 7, Blocks.WATER.defaultBlockState());
				}
				sections[i] = new LevelChunkSection(states, null);
			}
			return new World(new ProtoChunk(new ChunkPos(0, 0), UpgradeData.EMPTY, sections, null, null, HEIGHT, null, null));
		}

		@Override
		public BlockGetter getChunkForCollisions(int x, int z) {
			return x == 0 && z == 0 ? chunk : null;
		}

		@Override
		public WorldBorder getWorldBorder() {
			return new WorldBorder();
		}

		@Override
		public List<VoxelShape> getEntityCollisions(Entity entity, AABB box) {
			return List.of();
		}

		@Override
		public BlockEntity getBlockEntity(BlockPos pos) {
			return null;
		}

		@Override
		public BlockState getBlockState(BlockPos pos) {
			return chunk.getBlockState(pos);
		}

		@Override
		public FluidState getFluidState(BlockPos pos) {
			return chunk.getFluidState(pos);
		}

		@Override
		public int getHeight() {
			return HEIGHT.getHeight();
		}

		@Override
		public int getMinY() {
			return HEIGHT.getMinY();
		}
	}

	private static List<BlockPos> collisions(World world, AABB box) {
		var found = new ArrayList<BlockPos>();
		new BlockCollisions<>(world, (Entity) null, box, false, (pos, shape) -> pos.immutable()).forEachRemaining(found::add);
		return found;
	}

	@Test
	void collidesWithTheStoneAndNotWithTheWater() {
		var world = World.create();
		assertEquals(List.of(new BlockPos(3, 5, 7)), collisions(world, new AABB(0, 0, 0, 16, 32, 16)));
		assertEquals(List.of(), collisions(world, new AABB(0, 6, 0, 16, 32, 16)));
	}

	@Test
	void skyLightEndsAtTheStone() {
		var sources = new ChunkSkyLightSources(HEIGHT);
		sources.fillFrom(World.create().chunk);
		assertEquals(6, sources.getLowestSourceY(3, 7));
		assertEquals(6, sources.getLowestSourceY(8, 7));
		assertEquals(ChunkSkyLightSources.NEGATIVE_INFINITY, sources.getLowestSourceY(4, 7));
	}

	@Test
	void raysPassAirAndStopAtBlocks() {
		var world = World.create();
		Vec3 from = new Vec3(3.5, 20, 7.5), to = new Vec3(3.5, 0, 7.5);
		var hit = world.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty()));
		assertEquals(new BlockPos(3, 5, 7), hit.getBlockPos());
		assertEquals(6, hit.getLocation().y, 1e-6);
		var wet = new ClipContext(from.add(5, 0, 0), to.add(5, 0, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY,
				CollisionContext.empty());
		assertEquals(new BlockPos(8, 5, 7), world.clip(wet).getBlockPos());
		var dry = new ClipContext(from.add(5, 0, 0), to.add(5, 0, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE,
				CollisionContext.empty());
		assertEquals(HitResult.Type.MISS, world.clip(dry).getType());
	}

	private static final class Step implements BehaviorControl<LivingEntity> {
		private Behavior.Status status = Behavior.Status.STOPPED;

		@Override
		public Behavior.Status getStatus() {
			return status;
		}

		/** Nobody asks for them before 26.1. */
		public Set<MemoryModuleType<?>> getRequiredMemories() {
			return Set.of();
		}

		@Override
		public boolean tryStart(ServerLevel level, LivingEntity entity, long time) {
			return false;
		}

		@Override
		public void tickOrStop(ServerLevel level, LivingEntity entity, long time) {}

		@Override
		public void doStop(ServerLevel level, LivingEntity entity, long time) {}

		@Override
		public String debugString() {
			return "step";
		}
	}

	@Test
	void aBrainNoticesNewBehaviors() {
		var brain = Lately.brain();
		Step first = new Step(), second = new Step();
		first.status = second.status = Behavior.Status.RUNNING;
		Lately.add(brain, Activity.CORE, 1, first);
		assertEquals(List.of(first), brain.getRunningBehaviors());
		Lately.add(brain, Activity.CORE, 0, second);
		assertEquals(List.of(second, first), brain.getRunningBehaviors());
		first.status = Behavior.Status.STOPPED;
		assertEquals(List.of(second), brain.getRunningBehaviors());
		brain.removeAllBehaviors();
		assertEquals(List.of(), brain.getRunningBehaviors());
	}

	@Test
	void savedChunksComeBack() throws IOException {
		var bytes = new byte[100_000];
		for (int i = 0; i < bytes.length; i++) {
			bytes[i] = (byte) (i * i >> 5);
		}
		for (var version : List.of(RegionFileVersion.VERSION_DEFLATE, RegionFileVersion.VERSION_LZ4)) {
			var file = new ByteArrayOutputStream();
			try (var out = version.wrap(file)) {
				out.write(bytes, 0, 70_000);
				for (int i = 70_000; i < bytes.length; i++) {
					out.write(bytes[i]);
				}
			}
			assertFalse(file.size() == bytes.length);
			assertArrayEquals(bytes, version.wrap(new ByteArrayInputStream(file.toByteArray())).readAllBytes());
		}
	}

	@Test
	void teamsAreStillFound() {
		var scoreboard = new Scoreboard();
		assertNull(scoreboard.getPlayersTeam("someone"));
		var team = scoreboard.addPlayerTeam("team");
		scoreboard.addPlayerToTeam("someone", team);
		assertEquals(team, scoreboard.getPlayersTeam("someone"));
		assertNull(scoreboard.getPlayersTeam("else"));
	}
}
