package de.raindancer118.damascium.start;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ForkJoinPool;
import net.minecraft.SharedConstants;
import net.minecraft.client.color.block.BlockColors;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.client.renderer.texture.SpriteLoader;
import net.minecraft.client.resources.ClientPackSource;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.BlockStateModelLoader;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.client.resources.model.ModelManager;
import net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.RandomSource;
import net.minecraft.util.profiling.InactiveProfiler;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Makes all models of Minecraft on one thread and on all of them. */
class ModelOvenTest {
	private static MultiPackResourceManager resources;
	private static SpriteLoader.Preparations atlas;

	@BeforeAll
	static void game() throws ReflectiveOperationException {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		resources = new MultiPackResourceManager(PackType.CLIENT_RESOURCES,
				List.of((PackResources) call(ClientPackSource.class, "createVanillaPackSource", Path.of("none"))));
		atlas = new SpriteLoader(ResourceLocation.withDefaultNamespace("textures/atlas/blocks.png"), 16384, 256, 256)
				.loadAndStitch(resources, ResourceLocation.withDefaultNamespace("blocks"), 0, ForkJoinPool.commonPool()).join();
	}

	private static Object call(Class<?> type, String name, Object... values) throws ReflectiveOperationException {
		var method = Arrays.stream(type.getDeclaredMethods())
				.filter(any -> any.getName().equals(name) && any.getParameterCount() == values.length).findFirst().orElseThrow();
		method.setAccessible(true);
		return method.invoke(null, values);
	}

	@AfterEach
	void again() {
		ModelOven.isOff = false;
	}

	@SuppressWarnings("unchecked")
	private static ModelBakery bakery(boolean onAllCores) throws ReflectiveOperationException {
		ModelOven.isOff = !onAllCores;
		assertEquals(onAllCores, ModelOven.isSafe());
		var pool = ForkJoinPool.commonPool();
		var models = ((CompletableFuture<Map<ResourceLocation, BlockModel>>) call(ModelManager.class, "loadBlockModels",
				(ResourceManager) resources, pool)).join();
		var states = ((CompletableFuture<Map<ResourceLocation, List<BlockStateModelLoader.LoadedJson>>>) call(ModelManager.class,
				"loadBlockStates", (ResourceManager) resources, pool)).join();
		var bakery = new ModelBakery(BlockColors.createDefault(), InactiveProfiler.INSTANCE, models, states);
		bakery.bakeModels((name, material) -> atlas.regions().getOrDefault(material.texture(), atlas.missing()));
		return bakery;
	}

	private static List<Object> describe(BakedModel model, BlockState state) {
		var all = new ArrayList<Object>(List.of(model.getClass(), model.useAmbientOcclusion(), model.isGui3d(), model.usesBlockLight(),
				model.isCustomRenderer(), model.getParticleIcon().contents().name(), model.getOverrides().getClass()));
		for (var transform : ItemDisplayContext.values()) {
			all.add(model.getTransforms().getTransform(transform));
		}
		var sides = new ArrayList<Direction>(List.of(Direction.values()));
		sides.add(null);
		for (var side : sides) {
			for (int seed = 0; seed < 3; seed++) {
				model.getQuads(state, side, RandomSource.create(seed)).forEach(quad -> all.add(describe(quad)));
			}
		}
		return all;
	}

	private static List<Object> describe(BakedQuad quad) {
		return List.of(Arrays.hashCode(quad.getVertices()), quad.getTintIndex(), quad.getDirection(), quad.getSprite().contents().name(),
				quad.isShade());
	}

	@Test
	void allCoresMakeTheSameModels() throws ReflectiveOperationException {
		var expected = bakery(false).getBakedTopLevelModels();
		var actual = bakery(true).getBakedTopLevelModels();
		assertTrue(expected.size() > 20_000);
		assertEquals(expected.keySet(), actual.keySet());
		var states = new HashMap<Object, BlockState>();
		BuiltInRegistries.BLOCK.forEach(block -> block.getStateDefinition().getPossibleStates()
				.forEach(state -> states.put(BlockModelShaper.stateToModelLocation(state), state)));
		var same = new IdentityHashMap<BakedModel, BakedModel>();
		expected.forEach((name, model) -> {
			var other = actual.get(name);
			var state = states.get(name);
			assertEquals(describe(model, state), describe(other, state), name.toString());
			var before = same.putIfAbsent(model, other);
			if (before != null) {
				assertSame(before, other, name + " used to share its model");
			}
		});
	}

	@Test
	void statesThatLookTheSameStayTogether() throws ReflectiveOperationException {
		var expected = bakery(false).getModelGroups();
		var actual = bakery(true).getModelGroups();
		assertTrue(expected.size() > 10_000);
		assertEquals(expected.keySet(), actual.keySet());
		var numbers = new HashMap<Integer, Integer>();
		expected.forEach((state, group) -> assertEquals(numbers.computeIfAbsent(group, any -> actual.getInt(state)), actual.getInt(state),
				state.toString()));
		assertEquals(numbers.size(), new HashSet<>(numbers.values()).size());
		assertEquals(0, numbers.get(0));
	}

	@Test
	void whatNobodyHasLoadedIsLeftToMinecraft() {
		var known = Map.<ResourceLocation, net.minecraft.client.resources.model.UnbakedModel>of();
		var broken = BlockModel.fromString("{\"overrides\": [{\"predicate\": {\"custom_model_data\": 1}, \"model\": \"nobody:knows\"}]}");
		assertEquals(Map.of(),
				ModelOven.bake(Map.of(ModelBakery.MISSING_MODEL_VARIANT, broken), known, (name, material) -> atlas.missing()));
	}
}
