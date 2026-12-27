package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.device.GpuDevice;
import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.vulkan.ComputeDevice;
import de.raindancer118.damascium.vulkan.Software;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import net.minecraft.SharedConstants;
import net.minecraft.client.PrioritizeChunkUpdates;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.SectionPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.Util;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.joml.Matrix4f;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.lwjgl.system.MemoryUtil;

/** The whole engine in a world of nine chunks. Only the one in the middle has all its neighbours. */
class EngineTest {
	private static final Canvas.Mode USUAL = new Canvas.Mode(false, false, false, false, false);
	private static final int DISTANCE = 6;

	private static GpuDevice device;
	private static Canvas canvas;
	private static BlockModels models;
	private static List<Holder<Biome>> biomes;
	private static List<String> before;

	private final Random random = new Random(21);
	private final Set<Long> shown = new TreeSet<>();
	private Place place;
	private Scene scene;
	private Engine engine;

	@BeforeAll
	static void open() throws Exception {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		device = Software.open();
		models = Looks.load(true);
		biomes = Place.biomes(new Random(5));
		canvas = new Canvas(device);
		before = device.getLastDebugMessages();
	}

	@BeforeEach
	void enter() {
		do {
			place = new Place(random, Place.landscape(random), 0.3, biomes);
		} while (Stream.of(place.chunks).anyMatch(chunk -> chunk == null));
		look();
	}

	@AfterEach
	void leave() {
		if (engine != null) {
			engine.close();
		}
		scene.close();
		assertEquals(before, device.getLastDebugMessages());
	}

	/** Minecraft's terrain cannot be seen with a pack, so there would only be sky. */
	@Test
	void shaderPacksKeepTheTerrain() {
		assertFalse(Engine.isMissing(false));
		Settings.get().renderer = false;
		try {
			assertTrue(Engine.isMissing(false));
			assertFalse(Engine.isMissing(true));
		} finally {
			Settings.get().renderer = true;
		}
	}

	/** @return one that found out already which way to go, for the engine whether to draw what is hidden as well */
	static Trial decided(boolean second) {
		var trial = new Trial();
		for (int i = 0; i < 5; i++) {
			trial.took(false, second ? 2 : 1);
			trial.took(true, second ? 1 : 2);
		}
		return trial;
	}

	/** From somewhere else. */
	private void look() {
		look(new Scene(models, random, place, 15 + 30 * random.nextDouble()));
	}

	private void look(Scene next) {
		if (scene != null) {
			scene.close();
		}
		scene = next;
		Arrays.fill(scene.since, Scene.NOW - Scene.FADE);
	}

	private void begin() {
		begin(models);
	}

	private void begin(BlockModels models) {
		engine = new Engine(place.level, (section, read) -> {
			assertTrue(read <= Util.getNanos());
			shown.add(section);
		}, DISTANCE, new MeshStyle(models, true, place.blend, null));
		engine.terrain.trial = decided(false);
	}

	private void frame() {
		// Minecraft's projection for finding things is the usual one, only the depth it draws is reversed
		var usual = new Matrix4f().setPerspective((float) Math.toRadians(70), 1, 0.05F, 1024, true);
		var frustum = new Frustum(scene.view, usual);
		frustum.prepare(scene.camera.x, scene.camera.y, scene.camera.z);
		engine.update(scene.camera, frustum, true);
		assertTrue(engine.reach == null || engine.reach.holdsFor(scene.camera), "looked for from somewhere else");
		engine.project(scene.projection);
	}

	private void work() throws InterruptedException {
		for (int i = 0; i < 5000; i++) {
			frame();
			Software.submit();
			if (engine.isIdle()) {
				return;
			}
			Thread.sleep(1);
		}
		throw new AssertionError(engine.statistics());
	}

	/** Every pixel has to be what a mesh built from scratch gives. {@link TerrainTest} says whether that looks like Minecraft. */
	private Terrain.Step compare(String what) throws InterruptedException {
		return compare(what, true);
	}

	/**
	 * @param twice see {@link Canvas#draw}.
	 * @return how the engine did it
	 */
	private Terrain.Step compare(String what, boolean twice) throws InterruptedException {
		work();
		return compareNow(what, twice);
	}

	/** The same without another look at the world. */
	private Terrain.Step compareNow(String what, boolean twice) {
		assertTrue(engine.isViewComplete(), what);
		canvas.look(scene.projection, scene.camera);
		var terrain = prepare();
		var engines = canvas.draw(terrain, USUAL, twice);
		engine.endFrame();
		try (var fresh = new TerrainTest.Ours(scene, models)) {
			var everything = fresh.terrain();
			var expected = canvas.draw(everything, USUAL, false);
			// Otherwise the same could be missing in both
			assertEquals(Terrain.Step.RUNS, everything.step(), what);
			Scene.compareExactly(expected, engines, what);
		}
		return terrain.step();
	}

	private Terrain prepare() {
		return engine.prepare(scene.view, scene.camera, Looks.ATLAS_WIDTH, Looks.atlasHeight, Canvas.SIZE, Canvas.SIZE);
	}

	private Canvas.Picture drawNow(Canvas.Mode mode) {
		canvas.look(scene.projection, scene.camera);
		var picture = canvas.draw(prepare(), mode, true);
		engine.endFrame();
		return picture;
	}

	private boolean isReady(int column, int section) {
		return engine.isReady(
				new BlockPos((place.x + column % 3 - 1 << 4) + 8, (Place.LOWEST + section << 4) + 8, (place.z + column / 3 - 1 << 4) + 8));
	}

	@Test
	void looksLikeMinecrafts() throws InterruptedException {
		begin();
		for (int i = 0; i < 6; i++) {
			compare("view " + i);
			look();
		}
	}

	private void change(int blocks) {
		change(blocks, false);
	}

	private void change(int blocks, boolean byPlayer) {
		var kinds = Place.landscape(random);
		for (int i = 0; i < blocks; i++) {
			int section = random.nextInt(Place.SECTIONS);
			place.chunks[4].getSection(section).setBlockState(random.nextInt(16), random.nextInt(16), random.nextInt(16),
					kinds.get(random.nextInt(kinds.size())));
		}
		IntStream.range(0, Place.SECTIONS).forEach(i -> engine.sectionChanged(place.x, Place.LOWEST + i, place.z, byPlayer));
	}

	/** The menus prepare one kernel per picture, and the world takes those that are there. */
	@Test
	void takesTheKernelsOfTheMenu() {
		var card = ComputeDevice.of(device);
		Visibility.kernels = null;
		assertTrue(Visibility.prepare(card));
		assertNull(Visibility.kernels);
		for (int i = 0; i < 4; i++) {
			assertTrue(Visibility.prepare(card));
		}
		assertFalse(Visibility.prepare(card));
		var prepared = Visibility.kernels;
		assertNotNull(prepared);
		assertFalse(Visibility.prepare(card));
		begin();
		assertSame(prepared, Visibility.kernels);
	}

	/** Whichever buffer a full card refuses, the game goes on, and from the next frame on with less terrain. */
	@ParameterizedTest
	@ValueSource(booleans = {false, true})
	void goesOnWithoutMemory(boolean second) throws InterruptedException {
		int refused = 0;
		while (goesOnWithout(refused, second)) {
			refused++;
		}
		// Without a look at what is hidden there are fewer of them
		assertTrue(refused > (second ? 5 : 12), refused + " buffers");
		begin();
		compare("with enough of it");
	}

	/** @return whether there was a buffer with that number */
	private boolean goesOnWithout(int number, boolean second) throws InterruptedException {
		var left = new AtomicInteger(number);
		ComputeDevice.before = QuadMemoryTest.refusing(left);
		QuadMemory.deleteLeft();
		int far = 2 * VideoMemory.ENOUGH;
		try {
			assertTrue(Engine.begin(place.level, (section, read) -> {}, far, new MeshStyle(models, true, place.blend, null)));
			engine = Engine.current();
			engine.terrain.trial = decided(second);
			for (int i = 0; i < 5000 && left.get() >= 0 && !(engine.isIdle() && i > 3); i++) {
				frame();
				drawNow(USUAL);
				Software.submit();
				Thread.sleep(1);
			}
			boolean isRefused = left.get() < 0;
			assertEquals(isRefused, Engine.farthest() < far, () -> "buffer " + number);
			assertEquals(engine.terrain.isOut(), Engine.isOutdated(), () -> "buffer " + number);
			if (engine.terrain.isOut()) {
				frame();
				drawNow(USUAL);
			}
			return isRefused;
		} finally {
			ComputeDevice.before = bytes -> {};
			Engine.end();
			engine = null;
			Engine.nextWorld();
			Software.submit();
		}
	}

	/** Some of the buffers were replaced already by then. */
	@Test
	void drawsOnIfThereIsNoRoomToGrow() throws InterruptedException {
		ComputeDevice.wantsPages = false;
		try {
			QuadMemory.deleteLeft();
			begin();
			compare("before");
			var mesh = new Mesh();
			mesh.total = engine.terrain.memory.capacity();
			mesh.quads = MemoryUtil.memCalloc(mesh.total, Quads.BYTES);
			ComputeDevice.before = QuadMemoryTest.refusing(new AtomicInteger(1));
			assertFalse(engine.terrain.store(new Section(0, 0, 0, 0), mesh));
			mesh.free();
			Software.submit();
			look();
			compare("after");
		} finally {
			ComputeDevice.before = bytes -> {};
			ComputeDevice.wantsPages = true;
		}
	}

	/**
	 * Whatever happens between two frames, and in whichever way they are drawn.
	 * @param narrow makes work for the graphics card wrap around early, and takes many draws
	 */
	@ParameterizedTest
	@ValueSource(booleans = {false, true})
	void everyWayGivesTheSamePicture(boolean narrow) throws InterruptedException {
		if (narrow) {
			Visibility.kernels = Visibility.Kernels.compile(ComputeDevice.of(device), 2, 40);
		}
		try {
			drawInEveryWay();
		} finally {
			Visibility.kernels = null;
		}
	}

	private void drawInEveryWay() throws InterruptedException {
		begin();
		int[] steps = new int[Terrain.Step.values().length];
		for (int round = 0; round < 80; round++) {
			engine.terrain.trial = decided(random.nextInt(5) == 0);
			int what = random.nextInt(9);
			switch (what) {
				case 0 -> look();
				case 1 -> look(scene.moved(random, 0, 0.05));
				case 2 -> look(scene.moved(random, 0, 0.5));
				case 3 -> look(scene.moved(random, 1.5, 0.02));
				case 4 -> change(1 + random.nextInt(400));
				case 5 -> Engine.texturesChanged();
				// The list is only final after a second look
				default -> compare("round " + round + " still");
			}
			steps[compare("round " + round + " " + what, random.nextInt(8) != 0).ordinal()]++;
		}
		for (var step : List.of(Terrain.Step.RUNS, Terrain.Step.SAME, Terrain.Step.NEW)) {
			assertTrue(steps[step.ordinal()] >= 10, Arrays.toString(steps));
		}
	}

	/** @return how many quads per layer were drawn before the look at the depth, then how many afterwards */
	private int[] found() {
		try (var back = device.createBuffer(() -> "back", GpuBuffer.USAGE_MAP_READ | GpuBuffer.USAGE_COPY_DST,
				7 * QuadLists.COUNTER_BYTES)) {
			device.createCommandEncoder().copyToBuffer(engine.terrain.visibility.counts().slice(0, 7 * QuadLists.COUNTER_BYTES),
					back.slice());
			int[] counters = Software.read(back, 7 * QuadLists.COUNTER_BYTES / 4);
			return IntStream.rangeClosed(1, 6).map(i -> counters[i * QuadLists.COUNTER_BYTES / 4]).toArray();
		}
	}

	@Test
	void leavesOutWhatIsHidden() throws InterruptedException {
		// A tower with walls all around and anything inside
		for (int i = 0; i < Place.SECTIONS << 12; i++) {
			int x = i & 15;
			int z = i >> 4 & 15;
			int y = i >> 8;
			if (x == 0 || x == 15 || z == 0 || z == 15 || y == 0 || y == (Place.SECTIONS << 4) - 1) {
				place.chunks[4].getSection(y >> 4).setBlockState(x, y & 15, z, Blocks.STONE.defaultBlockState());
			}
		}
		begin();
		compare("first");
		int[] first = found();
		assertEquals(0, Arrays.stream(first, 0, 3).sum(), "Nothing was known before");
		int all = Arrays.stream(first, 3, 6).sum();
		assertEquals(Terrain.Step.NEW, compare("second"), "What only the new walls hide is still in the list");
		int[] second = found();
		int visible = Arrays.stream(second, 0, 3).sum();
		assertEquals(0, Arrays.stream(second, 3, 6).sum(), "All was drawn already");
		int walls = 16 * 16 + 2 * 16 * (Place.SECTIONS << 4);
		assertTrue(all > 2 * walls && visible > walls / 10 && visible <= walls,
				() -> visible + " of " + all + " visible, " + walls + " in the walls");
		assertEquals(Terrain.Step.SAME, compare("third"));
		Engine.texturesChanged();
		compare("fourth");
		assertArrayEquals(second, found());
	}

	@Test
	void showsChanges() throws InterruptedException {
		begin();
		compare("before");
		for (int round = 0; round < 6; round++) {
			change(400);
			compare("change " + round);
			look();
		}
	}

	/** Lemma 23: with Minecraft's option for it, a change is in the very next frame, and nothing older comes back later. */
	@ParameterizedTest
	@EnumSource(value = PrioritizeChunkUpdates.class, names = "NONE", mode = EnumSource.Mode.EXCLUDE)
	void whatMayNotWaitDoesNot(PrioritizeChunkUpdates hurry) throws InterruptedException {
		boolean byPlayer = hurry == PrioritizeChunkUpdates.PLAYER_AFFECTED;
		// So close to the middle all of them are nearby
		look(new Scene(models, random, place, byPlayer ? 15 : 2));
		begin();
		compare("before");
		for (int round = 0; round < 40; round++) {
			if (random.nextBoolean()) {
				// The workers are still busy with it when the next change comes
				engine.prioritize(PrioritizeChunkUpdates.NONE);
				change(200);
				frame();
			}
			engine.prioritize(hurry);
			change(200, byPlayer);
			frame();
			compareNow("round " + round, false);
			Software.submit();
			compare("after round " + round);
		}
	}

	/** Without the option, or if somebody else did it, the frame goes on. */
	@Test
	void whatMayWaitDoes() throws InterruptedException {
		begin();
		compare("before");
		int waited = 0;
		for (var hurry : List.of(PrioritizeChunkUpdates.NONE, PrioritizeChunkUpdates.PLAYER_AFFECTED)) {
			engine.prioritize(hurry);
			change(200, hurry == PrioritizeChunkUpdates.NONE);
			frame();
			waited += engine.isViewComplete() ? 0 : 1;
			Software.submit();
			compare(hurry.toString());
		}
		assertEquals(2, waited);
	}

	@Test
	void showsWhatWasEmptyOrGetsEmpty() throws InterruptedException {
		begin();
		compare("before");
		for (var state : List.of(Blocks.AIR, Blocks.STONE, Blocks.AIR)) {
			for (int i = 0; i < 4096; i++) {
				place.chunks[4].getSection(1).setBlockState(i & 15, i >> 8, i >> 4 & 15, state.defaultBlockState());
			}
			IntStream.range(0, Place.SECTIONS).forEach(i -> engine.sectionChanged(place.x, Place.LOWEST + i, place.z, false));
			compare(state.toString());
		}
	}

	/** Nothing gets built for the first time before all around is there, but what is there gets built again. */
	@Test
	void waitsForNeighboursOnce() throws InterruptedException {
		for (int column : new int[] {0, 5, 4}) {
			var chunk = place.chunks[column];
			place.chunks[column] = null;
			begin();
			work();
			assertFalse(isReady(4, 0), () -> "without " + column);
			place.chunks[column] = chunk;
			place.light(column, false);
			engine.chunkLoaded(place.x + column % 3 - 1, place.z + column / 3 - 1);
			work();
			assertFalse(isReady(4, 0), () -> "in the dark " + column);
			place.light(column, true);
			engine.chunkLoaded(place.x + column % 3 - 1, place.z + column / 3 - 1);
			compare("with " + column);
			assertTrue(isReady(4, 0));
			assertFalse(isReady(3, 0));
			engine.close();
		}
		begin();
		compare("all");
		for (int column : new int[] {1, 2, 3}) {
			place.chunks[column] = null;
		}
		IntStream.range(0, Place.SECTIONS).forEach(i -> engine.sectionChanged(place.x, Place.LOWEST + i, place.z, false));
		compare("alone");
	}

	private void setSection(int section, Block block) {
		for (int i = 0; i < 4096; i++) {
			place.chunks[4].getSection(section).setBlockState(i & 15, i >> 8, i >> 4 & 15, block.defaultBlockState());
		}
	}

	private void sectionsChanged() {
		IntStream.range(0, Place.SECTIONS).forEach(i -> engine.sectionChanged(place.x, Place.LOWEST + i, place.z, false));
	}

	/** The workers show what was behind it, so until they are done it has to stay. */
	@Test
	void whatGetsEmptyLeavesNoHole() throws InterruptedException {
		for (int i = 0; i < 4; i++) {
			setSection(i, Blocks.STONE);
		}
		begin();
		compare("before");
		var before = drawNow(USUAL);
		setSection(2, Blocks.AIR);
		sectionsChanged();
		frame();
		Scene.compareExactly(before, drawNow(USUAL), "the frame after it");
		Software.submit();
		compare("later");
	}

	/** Nothing of a section inside of rock is drawn, but it blocks the view. */
	@Test
	void whatGetsEmptyDoesNotBlockTheView() throws InterruptedException {
		for (int i = 0; i < 9; i++) {
			var chunk = place.chunks[i];
			for (int at = 0; at < Place.SECTIONS << 12; at++) {
				chunk.getSection(at >> 12).setBlockState(at & 15, at >> 8 & 15, at >> 4 & 15, Blocks.STONE.defaultBlockState());
			}
		}
		begin();
		work();
		int slot = engine.grid.slot(place.x, Place.LOWEST + 1, place.z);
		assertNull(engine.sections[slot]);
		assertEquals(0, engine.grid.sight[slot]);
		setSection(1, Blocks.AIR);
		sectionsChanged();
		work();
		assertEquals(Grid.OPEN, engine.grid.sight[slot]);
	}

	/** The server may forget a chunk and send it again before the next frame. */
	@ParameterizedTest
	@ValueSource(booleans = {false, true})
	void comesBackAfterLeavingAtOnce(boolean floating) throws InterruptedException {
		if (floating) {
			setSection(0, Blocks.AIR);
		}
		var corner = place.chunks[0];
		var middle = place.chunks[4];
		place.chunks[0] = null;
		begin();
		work();
		place.chunks[0] = corner;
		engine.chunkLoaded(place.x - 1, place.z - 1);
		place.chunks[4] = null;
		frame();
		frame();
		place.chunks[4] = middle;
		engine.chunkLoaded(place.x, place.z);
		sectionsChanged();
		compare("back again");
		IntStream.range(0, Place.SECTIONS).forEach(i -> assertTrue(isReady(4, i), () -> "section " + i));
	}

	/** The search for the next section may be done when the camera is somewhere else already. */
	@Test
	void jumps() throws InterruptedException {
		begin();
		compare("before");
		for (int i = 0; i < 200; i++) {
			look(new Scene(models, random, place, 15 + 45 * random.nextDouble()));
			frame();
			Software.submit();
			Thread.sleep(random.nextInt(3));
		}
		compare("after");
	}

	/**
	 * Mods built for another version fail with errors rather than exceptions.
	 * @param early whether that happens before the first block is built
	 */
	@ParameterizedTest
	@ValueSource(booleans = {false, true})
	void goesOnAfterAnError(boolean early) throws InterruptedException {
		setSection(1, Blocks.STONE);
		place.chunks[4].getSection(1).setBlockState(3, 15, 3, Blocks.GRASS_BLOCK.defaultBlockState());
		setSection(2, Blocks.AIR);
		begin(Loaded.failing(models, early));
		work();
		IntStream.range(0, Place.SECTIONS).forEach(i -> assertTrue(isReady(4, i), () -> "section " + i));
		assertEquals(early, engine.sections[engine.grid.slot(place.x, Place.LOWEST + 1, place.z)] == null, "The stone is still there");
	}

	@Test
	void tellsWhatIsShown() throws InterruptedException {
		begin();
		compare("first");
		var all = IntStream.range(0, Place.SECTIONS).mapToObj(i -> SectionPos.asLong(place.x, Place.LOWEST + i, place.z))
				.filter(this::hasBlocks).toList();
		assertEquals(new TreeSet<>(all), shown);
		shown.clear();
		engine.sectionChanged(place.x, Place.LOWEST + 2, place.z, false);
		work();
		assertEquals(Set.of(SectionPos.asLong(place.x, Place.LOWEST + 2, place.z)), shown);
	}

	private boolean hasBlocks(long section) {
		return !place.chunks[4].getSection(SectionPos.y(section) - Place.LOWEST).hasOnlyAir();
	}

	@Test
	void newSectionsAppearSlowly() throws InterruptedException {
		begin();
		engine.configure(3_600_000, true);
		work();
		assertFalse(isReady(4, 0));
		engine.configure(0, true);
		assertTrue(isReady(4, 0));
	}

	/** The sides of a panorama all get drawn before the first of them is submitted. */
	@Test
	void manyViewsInOneFrame() throws InterruptedException {
		begin();
		work();
		canvas.look(scene.projection, scene.camera);
		var views = IntStream.range(0, 6).mapToObj(i -> {
			frame();
			return engine.prepare(scene.view, scene.camera, Looks.ATLAS_WIDTH, Looks.atlasHeight, Canvas.SIZE, Canvas.SIZE);
		}).toList();
		var first = canvas.draw(views.getFirst(), USUAL);
		Scene.compareExactly(first, canvas.draw(views.getLast(), USUAL), "last view");
		engine.endFrame();
		RenderSystem.getDynamicUniforms().reset();
	}

	/** Whatever the last engine wrote into them, the picture is that of new ones. */
	@Test
	void theNextOneGetsTheLargeBuffers() throws InterruptedException {
		begin();
		compare("first");
		for (int round = 0; round < 6; round++) {
			var large = engine.terrain.large();
			assertEquals(5, large.size());
			engine.leave();
			look();
			change(400);
			begin();
			assertEquals(large, engine.terrain.large());
			compare("round " + round);
		}
	}

	@Test
	void nobodyKeepsLargeBuffersInVain() {
		begin();
		var large = engine.terrain.large();
		engine.close();
		assertTrue(large.stream().allMatch(GpuBuffer::isClosed), "nobody comes for them");
		begin();
		large = engine.terrain.large();
		engine.leave();
		assertTrue(large.stream().noneMatch(GpuBuffer::isClosed));
		try (var little = new ComputeRenderer(Place.SECTIONS, 4 * Quads.BLOCK, null, new QuadShapes())) {
			assertTrue(large.stream().allMatch(GpuBuffer::isClosed), "far too large");
			assertTrue(little.large().stream().noneMatch(GpuBuffer::isClosed));
		}
		begin();
	}

	/** Workers may still be busy then. */
	@Test
	void endsAnyTime() throws InterruptedException {
		for (int frames = 0; frames < 20; frames++) {
			begin();
			for (int i = 0; i < frames; i++) {
				frame();
				Software.submit();
			}
			engine.close();
		}
		begin();
		compare("the last one");
	}
}
