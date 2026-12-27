package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.renderpearl.api.textures.GpuTextureView;
import de.raindancer118.damascium.engine.GlState;
import de.raindancer118.damascium.shaders.AlphaTest;
import de.raindancer118.damascium.shaders.DistantInputs;
import de.raindancer118.damascium.shaders.Inputs;
import de.raindancer118.damascium.shaders.Macros;
import de.raindancer118.damascium.shaders.ProgramId;
import de.raindancer118.damascium.shaders.Shader;
import de.raindancer118.damascium.shaders.ShaderPack;
import de.raindancer118.damascium.shaders.Stage;
import de.raindancer118.damascium.shading.Texts;
import de.raindancer118.damascium.vulkan.Software;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.function.IntSupplier;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL13C;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL42C;
import org.lwjgl.opengl.GL45C;

/** All ways to draw far terrain with a pack have to end in the same picture. See docs/proof/far.md, 5. */
class FarPackTest {
	private static final int SIZE = 256;
	private static final int MARKS_UNIT = 5;
	private static final int DEPTH_UNIT = 6;
	/** Of 255. The corners are rounded once more if a pixel works them out itself. */
	private static final int MOST_OFF = 2;
	private static final String VERTEX = """
			#version 120
			varying vec4 color; varying vec3 normal; varying vec2 place;
			void main() {
				gl_Position = ftransform();
				color = gl_Color;
				normal = gl_Normal;
				place = (gl_ModelViewMatrix * gl_Vertex).xy * 0.01;
			}
			""";
	private static final String FRAGMENT = """
			#version 120
			varying vec4 color; varying vec3 normal; varying vec2 place;
			void main() {
				gl_FragData[0] = vec4(color.rgb * (0.7 + 0.3 * dot(normal, vec3(0.2, 0.8, 0.5))), 1.0) + vec4(fract(place) * 0.1, 0.0, 0.0);
			}
			""";

	/** What the game would say. */
	private record Sight() implements FarEye {
		@Override
		public int height() {
			return SIZE;
		}

		@Override
		public int nearBlocks() {
			return 96;
		}

		@Override
		public boolean isPaused() {
			return false;
		}

		@Override
		public GpuTextureView atlas() {
			throw new AssertionError();
		}
	}

	private final Matrix4f projection = new Matrix4f().perspective(1.2F, 1, 1, 4000);
	private final Matrix4f view = new Matrix4f().rotateX(0.6F).rotateY(0.4F);
	private final Vec3 camera = new Vec3(1000.3, 180.6, -2000.7);
	private int colors;
	private int marks;
	private int depth;
	private int ofColors;
	private int ofMarks;

	private static int texture(int format) {
		int texture = GL11C.glGenTextures();
		GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, texture);
		GL42C.glTexStorage2D(GL11C.GL_TEXTURE_2D, 1, format, SIZE, SIZE);
		GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_MIN_FILTER, GL11C.GL_NEAREST);
		GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_MAG_FILTER, GL11C.GL_NEAREST);
		return texture;
	}

	private int framebuffer(int color) {
		int framebuffer = GL30C.glGenFramebuffers();
		GL30C.glBindFramebuffer(GL30C.GL_FRAMEBUFFER, framebuffer);
		GL30C.glFramebufferTexture2D(GL30C.GL_FRAMEBUFFER, GL30C.GL_COLOR_ATTACHMENT0, GL11C.GL_TEXTURE_2D, color, 0);
		GL30C.glFramebufferTexture2D(GL30C.GL_FRAMEBUFFER, GL30C.GL_DEPTH_ATTACHMENT, GL11C.GL_TEXTURE_2D, depth, 0);
		assertEquals(GL30C.GL_FRAMEBUFFER_COMPLETE, GL30C.glCheckFramebufferStatus(GL30C.GL_FRAMEBUFFER));
		return framebuffer;
	}

	/** Hills of single faces and large ones, in several meshes that stand in different places. */
	private static FarTerrain.Mesh land(Random random, boolean arePlants) {
		var faces = new FarFaces();
		for (int i = 0; i < 700; i++) {
			int side = arePlants ? FarFaces.NORTH + random.nextInt(4) : random.nextInt(6);
			int size = arePlants ? 1 : 1 << random.nextInt(6);
			faces.add(side, random.nextInt(200), 60 + random.nextInt(40), random.nextInt(200), size, 1 + random.nextInt(size), 0xF0, 1,
					0xFF000000 | random.nextInt(1 << 24), 0, random.nextInt(256));
		}
		return FarTerrain.get().add(FarTerrain.pack(faces), arePlants);
	}

	private IntSupplier binding(Shader shader, int framebuffer) {
		int id = Program.link("far terrain", Program.compile(GL20C.GL_VERTEX_SHADER, shader.sources.get(Stage.VERTEX)),
				Program.compile(GL20C.GL_FRAGMENT_SHADER, shader.sources.get(Stage.FRAGMENT))).id();
		return () -> {
			GlState._glUseProgram(id);
			var program = Program.of(id);
			program.set("iris_ModelViewMat", view);
			program.set("iris_ProjMat", projection);
			program.set("damascium_Marks", MARKS_UNIT);
			program.set("damascium_FarDepth", DEPTH_UNIT);
			program.set("iris_NearDepth", DEPTH_UNIT);
			GL30C.glBindFramebuffer(GL30C.GL_FRAMEBUFFER, framebuffer);
			return id;
		};
	}

	private int[] draw(FarPack.Ways ways) {
		begin();
		pack.drawVisible(ways, view, projection, camera, depth, SIZE, SIZE, true, null);
		return end();
	}

	/** Every side of every mesh, each of them on its own, so that no list can leave one out. */
	private int[] drawWhole(FarPack.Programs programs) {
		var terrain = FarTerrain.get();
		var meshes = List.copyOf(terrain.listed);
		// Every place is in it. The upper number says how large a pixel is
		var everywhere = new Matrix4f().zero().m11(projection.m11()).m33(1E9F);
		begin();
		pack.isWhole = true;
		for (var mesh : meshes) {
			terrain.beginList();
			terrain.list(mesh, mesh.x, mesh.y, mesh.z);
			pack.drawVisible(new FarPack.Ways(programs, null, null), view, everywhere, camera, depth, SIZE, SIZE, true, null);
		}
		pack.isWhole = false;
		terrain.beginList();
		meshes.forEach(mesh -> terrain.list(mesh, mesh.x, mesh.y, mesh.z));
		return end();
	}

	private void begin() {
		GL30C.glBindFramebuffer(GL30C.GL_FRAMEBUFFER, ofMarks);
		GL30C.glClearBufferuiv(GL11C.GL_COLOR, 0, new int[] {-1, -1, -1, -1});
		GL30C.glBindFramebuffer(GL30C.GL_FRAMEBUFFER, ofColors);
		GL11C.glClearColor(0, 0, 0, 0);
		GL11C.glClearDepth(1);
		GL11C.glClear(GL11C.GL_COLOR_BUFFER_BIT | GL11C.GL_DEPTH_BUFFER_BIT);
		bind(MARKS_UNIT, marks);
		bind(DEPTH_UNIT, depth);
		GlState._enableDepthTest();
		GlState._depthFunc(GL11C.GL_LEQUAL);
		GlState._enableCull();
		GlState._viewport(0, 0, SIZE, SIZE);
	}

	private int[] end() {
		GL30C.glBindFramebuffer(GL30C.GL_FRAMEBUFFER, ofColors);
		var pixels = new int[SIZE * SIZE];
		GL11C.glReadPixels(0, 0, SIZE, SIZE, GL11C.GL_RGBA, GL11C.GL_UNSIGNED_BYTE, pixels);
		assertEquals(0, GL11C.glGetError());
		return pixels;
	}

	private static void bind(int unit, int texture) {
		GL13C.glActiveTexture(GL13C.GL_TEXTURE0 + unit);
		GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, texture);
		GL13C.glActiveTexture(GL13C.GL_TEXTURE0);
	}

	private FarPack pack;

	@BeforeAll
	static void open() throws Exception {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		Software.openGl();
		GL45C.glClipControl(GL20C.GL_LOWER_LEFT, GL45C.GL_NEGATIVE_ONE_TO_ONE);
	}

	private ShaderPack prepare(Path folder) throws Exception {
		var shaders = Files.createDirectory(folder.resolve("shaders"));
		for (var name : new String[] {"dh_terrain", "gbuffers_terrain"}) {
			Files.writeString(shaders.resolve(name + ".vsh"), VERTEX);
			Files.writeString(shaders.resolve(name + ".fsh"), FRAGMENT);
		}
		colors = texture(GL11C.GL_RGBA8);
		marks = texture(GL30C.GL_R32UI);
		depth = texture(GL30C.GL_DEPTH_COMPONENT32F);
		ofColors = framebuffer(colors);
		ofMarks = framebuffer(marks);
		pack = new FarPack(new Sight());
		FarTerrain.get().leaveOut(NearSections.NONE);
		FarTerrain.get().beginList();
		return ShaderPack.open(folder, Map.of(), new Macros(Map.of()), Set.of());
	}

	@Test
	void everyWayEndsInTheSamePicture(@TempDir Path folder) throws Exception {
		try (var opened = prepare(folder)) {
			var random = new Random(3);
			// The outer ones are only partly in the picture
			for (int i = 0; i < 12; i++) {
				FarTerrain.get().list(land(random, i % 3 == 2), 700 + 200 * (i % 4), 0, -2300 - 200 * (i / 4));
			}
			var programs = opened.dimension("minecraft:overworld");
			// Packs that take plants for leaves, and those that ask for a material of their own
			for (int material : new int[] {0, 16}) {
				check(programs.program(ProgramId.DH_TERRAIN).translate(DistantInputs.opaqueTerrain(corners(false)), AlphaTest.OFF),
						programs.program(ProgramId.DH_TERRAIN).translate(DistantInputs.plants(corners(true), material), AlphaTest.OFF));
			}
			check(programs.program(ProgramId.TERRAIN_SOLID).translate(nearby(false), AlphaTest.OFF),
					programs.program(ProgramId.TERRAIN_SOLID).translate(nearby(true), AlphaTest.OFF));
		}
	}

	/** Everything is added up, so that a part would be seen if it is missing or there twice. See docs/proof/horizon.md, 10. */
	@Test
	void waterIsTheSameInParts(@TempDir Path folder) throws Exception {
		try (var opened = prepare(folder)) {
			var random = new Random(5);
			for (int i = 0; i < 16; i++) {
				FarTerrain.get().list(sea(random), 700 + 256 * (i % 4), 0, -2256 - 256 * (i / 4));
			}
			var water = opened.dimension("minecraft:overworld").terrain(ProgramId.WATER)
					.translate(DistantInputs.waterNearby(Texts.lines(FarPack.sharedInputs()), false), AlphaTest.OFF);
			var bindProgram = binding(water, withoutDepth());
			var whole = drawSea(bindProgram, 0);
			long filled = Arrays.stream(whole).filter(pixel -> pixel != 0).count();
			// Three tenths of the sea are there
			assertTrue(filled > SIZE * SIZE / 20, filled + " pixels");
			for (float end : new float[] {150, 300, 5000}) {
				int wrong = different(whole, drawSea(bindProgram, end));
				assertTrue(wrong <= SIZE * SIZE / 1000, wrong + " pixels are different");
			}
		}
	}

	/** Distant Horizons also hands over faces while nothing far away is drawn. */
	@Test
	void facesOutliveThePictureTheyCameIn(@TempDir Path folder) throws Exception {
		try (var opened = prepare(folder)) {
			var water = opened.dimension("minecraft:overworld").terrain(ProgramId.WATER)
					.translate(DistantInputs.waterNearby(Texts.lines(FarPack.sharedInputs()), false), AlphaTest.OFF);
			var bindProgram = binding(water, withoutDepth());
			var pictures = new int[2][];
			for (int i = 0; i < pictures.length; i++) {
				FarTerrain.get().beginList();
				FarTerrain.get().list(sea(new Random(7)), 900, 0, -2256);
				if (i == 1) {
					FarTerrain.sendRest();
					Software.submitAll();
				}
				pictures[i] = drawSea(bindProgram, 0);
			}
			assertTrue(Arrays.stream(pictures[0]).anyMatch(pixel -> pixel != 0));
			assertArrayEquals(pictures[0], pictures[1]);
		}
	}

	/** Surfaces that end where a section does, like those of TileMesher. */
	private static FarTerrain.Mesh sea(Random random) {
		var faces = new FarFaces();
		for (int i = 0; i < 300; i++) {
			int x = random.nextInt(16);
			int z = random.nextInt(16);
			faces.add(FarFaces.UP, 16 * random.nextInt(16) + x, 60 + random.nextInt(3), 16 * random.nextInt(16) + z,
					1 + random.nextInt(16 - x), 1 + random.nextInt(16 - z), 0xF0, 12, 0xFF202020 | random.nextInt(1 << 24), 0, 0);
		}
		return FarTerrain.get().add(FarTerrain.pack(faces), false);
	}

	private int[] drawSea(IntSupplier bindProgram, float cutEnd) {
		GL30C.glBindFramebuffer(GL30C.GL_FRAMEBUFFER, ofColors);
		GL11C.glClearColor(0, 0, 0, 0);
		// Nothing is in front of it
		GL11C.glClearDepth(1);
		GL11C.glClear(GL11C.GL_COLOR_BUFFER_BIT | GL11C.GL_DEPTH_BUFFER_BIT);
		bind(DEPTH_UNIT, depth);
		GlState._disableDepthTest();
		GlState._disableCull();
		GlState._viewport(0, 0, SIZE, SIZE);
		GL11C.glEnable(GL11C.GL_BLEND);
		GL11C.glBlendFunc(GL11C.GL_ONE, GL11C.GL_ONE);
		pack.drawAll(bindProgram, view, projection, camera, cutEnd);
		GL11C.glDisable(GL11C.GL_BLEND);
		GL30C.glBindFramebuffer(GL30C.GL_FRAMEBUFFER, ofColors);
		var pixels = new int[SIZE * SIZE];
		GL11C.glReadPixels(0, 0, SIZE, SIZE, GL11C.GL_RGBA, GL11C.GL_UNSIGNED_BYTE, pixels);
		assertEquals(0, GL11C.glGetError());
		return pixels;
	}

	/** As {@link FarQuadsTest} has them, but none that lets light through. */
	private static List<long[]> facesOfDistantHorizons(Random random) {
		var faces = new ArrayList<long[]>();
		for (int i = 0; i < 700; i++) {
			var face = ForeignFaces.plain(random, 1 + random.nextInt(200), 0xFF);
			if (i % 10 == 0) {
				// No rectangle any more, or not one along the grid
				face[2 * random.nextInt(4)] += 1 + random.nextInt(3) | (long) random.nextInt(4) << 32;
			}
			faces.add(face);
		}
		return faces;
	}

	/** Draws the corners as they came, see {@link DistantInputs#terrain}. */
	private void drawCorners(Shader shader, List<long[]> faces, Vector3f corner) {
		int id = binding(shader, ofColors).getAsInt();
		Program.of(id).set("iris_ModelOffset", corner.x, corner.y, corner.z);
		int vertices = GL30C.glGenVertexArrays();
		GlState._glBindVertexArray(vertices);
		int buffer = GL15C.glGenBuffers();
		GL15C.glBindBuffer(GL15C.GL_ARRAY_BUFFER, buffer);
		GL15C.glBufferData(GL15C.GL_ARRAY_BUFFER, ForeignFaces.bytes(faces), GL15C.GL_STATIC_DRAW);
		int place = GL20C.glGetAttribLocation(id, "iris_Place");
		int color = GL20C.glGetAttribLocation(id, "iris_Color");
		int extra = GL20C.glGetAttribLocation(id, "iris_Extra");
		GL30C.glVertexAttribIPointer(place, 4, GL11C.GL_UNSIGNED_SHORT, 16, 0);
		GL20C.glVertexAttribPointer(color, 4, GL11C.GL_UNSIGNED_BYTE, true, 16, 8);
		GL30C.glVertexAttribIPointer(extra, 4, GL11C.GL_UNSIGNED_BYTE, 16, 12);
		for (int attribute : new int[] {place, color, extra}) {
			GL20C.glEnableVertexAttribArray(attribute);
		}
		for (int first = 0; first < 4 * faces.size(); first += 4) {
			// The same two triangles as everywhere else
			GL11C.glDrawArrays(GL11C.GL_TRIANGLE_FAN, first, 4);
		}
		GL15C.glDeleteBuffers(buffer);
		GL30C.glDeleteVertexArrays(vertices);
	}

	@Test
	void facesOfDistantHorizonsLookAsTheyCameIn(@TempDir Path folder) throws Exception {
		try (var opened = prepare(folder)) {
			var program = opened.dimension("minecraft:overworld").program(ProgramId.DH_TERRAIN);
			var direct = program.translate(DistantInputs.opaqueTerrain(null), AlphaTest.OFF);
			var random = new Random(7);
			var terrain = FarTerrain.get();
			begin();
			for (int i = 0; i < 12; i++) {
				var faces = facesOfDistantHorizons(random);
				int x = 700 + 200 * (i % 4);
				int z = -2300 - 200 * (i / 4);
				drawCorners(direct, faces, new Vector3f((float) (x - camera.x), (float) -camera.y, (float) (z - camera.z)));
				terrain.list(terrain.add(ForeignFaces.bytes(faces), faces.size()), x, 0, z);
			}
			var expected = end();
			long filled = Arrays.stream(expected).filter(pixel -> pixel != 0).count();
			assertTrue(filled > SIZE * SIZE / 4, filled + " pixels");
			var solid = program.translate(DistantInputs.opaqueTerrain(Texts.lines(FarPack.FOREIGN + FarPack.inputs(true, false))),
					AlphaTest.OFF);
			var ofFaces = new FarPack.Programs(binding(solid, ofColors), null, true);
			for (var ways : List.of(new FarPack.Ways(ofFaces, null, null),
					new FarPack.Ways(ofFaces, new FarPack.Programs(binding(solid.depthOnly(), ofColors), null, false), null),
					new FarPack.Ways(ofFaces, new FarPack.Programs(binding(solid.marking(0), ofMarks), null, true),
							new FarPack.Programs(binding(solid.ofMarks(0), withoutDepth()), null, true)))) {
				pack.trial = new Trial();
				pack.colorTrial = new Trial();
				for (int i = 0; i < 4; i++) {
					int wrong = different(expected, draw(ways));
					assertTrue(wrong <= SIZE * SIZE / 1000, wrong + " pixels are different");
				}
			}
		}
	}

	private static String corners(boolean arePlants) {
		return Texts.lines(FarPack.inputs(true, arePlants));
	}

	private static Inputs nearby(boolean arePlants) {
		return DistantInputs.nearby(corners(arePlants), arePlants);
	}

	private void check(Shader solid, Shader plants) {
		var ofFaces = new FarPack.Programs(binding(solid, ofColors), binding(plants, ofColors), true);
		var expected = drawWhole(ofFaces);
		long filled = Arrays.stream(expected).filter(pixel -> pixel != 0).count();
		assertTrue(filled > SIZE * SIZE / 4, filled + " pixels");
		assertSame(expected, new FarPack.Ways(ofFaces, null, null));
		assertSame(expected, new FarPack.Ways(ofFaces,
				new FarPack.Programs(binding(solid.depthOnly(), ofColors), binding(plants.depthOnly(), ofColors), false), null));
		assertSame(expected, new FarPack.Ways(ofFaces,
				new FarPack.Programs(binding(solid.marking(0), ofMarks), binding(plants.marking(1), ofMarks), true),
				new FarPack.Programs(binding(solid.ofMarks(0), withoutDepth()), binding(plants.ofMarks(1), withoutDepth()), true)));
		var faces = new int[SIZE * SIZE];
		GL30C.glBindFramebuffer(GL30C.GL_FRAMEBUFFER, ofMarks);
		GL11C.glReadPixels(0, 0, SIZE, SIZE, GL30C.GL_RED_INTEGER, GL11C.GL_UNSIGNED_INT, faces);
		assertEquals(filled, Arrays.stream(faces).filter(face -> face != -1).count());
	}

	/** Nothing may be read while it is drawn into. */
	private int withoutDepth() {
		int framebuffer = framebuffer(colors);
		GL30C.glFramebufferTexture2D(GL30C.GL_FRAMEBUFFER, GL30C.GL_DEPTH_ATTACHMENT, GL11C.GL_TEXTURE_2D, 0, 0);
		return framebuffer;
	}

	private void assertSame(int[] expected, FarPack.Ways ways) {
		pack.trial = new Trial();
		pack.colorTrial = new Trial();
		// New trials take turns: every second picture begins with the depth, and every second one of those colors the other way
		for (int i = 0; i < 4; i++) {
			int wrong = different(expected, draw(ways));
			assertTrue(wrong <= (i % 2 == 0 ? 0 : SIZE * SIZE / 1000), wrong + " pixels are different");
		}
	}

	private static int different(int[] expected, int[] picture) {
		int count = 0;
		for (int i = 0; i < expected.length; i++) {
			boolean isDifferent = false;
			for (int shift = 0; shift < 32; shift += 8) {
				isDifferent |= Math.abs((expected[i] >>> shift & 255) - (picture[i] >>> shift & 255)) > MOST_OFF;
			}
			count += isDifferent ? 1 : 0;
		}
		return count;
	}
}
