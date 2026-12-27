package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import de.raindancer118.damascium.Game;
import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.engine.GlState;
import de.raindancer118.damascium.shading.TerrainPasses;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntSupplier;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector2f;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL43C;
import org.lwjgl.system.MemoryUtil;

/** Draws {@link FarTerrain} with the programs of a shader pack. */
public final class FarPack {
	/**
	 * Each of these binds a program with all it needs but the corners, and returns its number.
	 *
	 * @param plants null if none are listed
	 * @param hasColors whether they write anything besides the depth
	 */
	public record Programs(IntSupplier solid, IntSupplier plants, boolean hasColors) {}

	/**
	 * How to get the same picture. The first one is always there, the others may be null.
	 *
	 * @param ofFaces draw everything at once
	 * @param ofDepth leave out the same pixels and write the same depth, but no color, so that the others only have to work for what is
	 * seen
	 * @param ofPixels color everything that these have marked, without any face, instead of the first ones. See docs/proof/far.md, 5
	 */
	public record Ways(Programs ofFaces, Programs ofDepth, Programs ofPixels) {}

	/** In front of {@link #inputs}, if the meshes come from Distant Horizons. */
	public static final String FOREIGN = "#define FOREIGN\n";

	private static FarPack only;

	private final FarTerrain terrain = FarTerrain.get();
	public final NearEdge edge = terrain.edge;
	/** What is drawn at once, and where the graphics card finds it. */
	private record Lot(FarDraws draws, FrameMemory memory) {}

	private final List<Lot> lots = new ArrayList<>();
	private int used;
	private final Map<Integer, Program> programs = new HashMap<>();
	private final float[] numbers = new float[4];
	/** Whether the depth comes first. */
	Trial trial = new Trial();
	/** Draws the sides that look away as well, to compare with. */
	boolean isWhole;
	private final PackStopwatch stopwatch = new PackStopwatch((second, nanos) -> trial.took(second, nanos));
	/** Whether pixels get their colors without any face once the depth is there. It takes longer if a pack does little for a pixel. */
	Trial colorTrial = new Trial();
	private final PackStopwatch colorStopwatch = new PackStopwatch((second, nanos) -> colorTrial.took(second, nanos));
	/** What draws the screen needs nothing, but OpenGL wants something bound. */
	private int nothing;
	private final FarEye sight;
	/** Null if the graphics card cannot do that. */
	private CornerFeedback feedback;
	/** Where the picture has a place if the pack moves nothing, null while nobody asks the corners. */
	private Matrix4f unmoved;
	/** By how many blocks it may be shifted for each block of distance. */
	private float perBlock;

	FarPack(FarEye sight) {
		this.sight = sight;
	}

	/** The only one. Only on the render thread. */
	public static FarPack get() {
		if (only == null) {
			only = new FarPack(FarEye.GAME);
		}
		return only;
	}

	public static boolean isPossible() {
		return FarTerrain.isPossible();
	}

	/** Everything of a picture was drawn. */
	public static void endFrame() {
		if (only != null) {
			only.lots.forEach(lot -> lot.memory.endFrame());
			only.used = 0;
			if (only.feedback != null) {
				only.feedback.update();
			}
		}
	}

	/**
	 * @param isListed whether the corners are those of the picture, and not of its shadows or of what blends
	 * @return what goes in front of the vertex shader of a pack, and for the pixels of far terrain
	 */
	public static String inputs(boolean isListed, boolean arePlants) {
		return (isListed ? PackPainter.told() : "") + (arePlants ? "#define PLANTS\n" : "") + ShaderTexts.whole("farpack.glsl")
				+ ShaderTexts.whole("pattern.glsl") + ShaderTexts.whole("look.glsl");
	}

	/**
	 * For all faces whose blocks may be drawn in some pixels and not in others. It declares damascium_isShared, whether that is so,
	 * damascium_Ring (see {@link NearEdge#describe}) and ringEnd().
	 */
	public static String sharedInputs() {
		return "#define SHARED\n" + cutInputs() + ShaderTexts.whole("ring.glsl");
	}

	/** For large faces that blend, with a pack that expects single blocks. They are drawn in parts where the player could tell. */
	public static String cutInputs() {
		return "#define CUT\n" + inputs(false, false);
	}

	/** @param reshapes whether the pack that comes makes triangles of its own behind the corners */
	public void restart(boolean reshapes) {
		forgetPrograms();
		if (feedback == null && !PackPainter.told().isEmpty()) {
			feedback = new CornerFeedback();
		}
		if (feedback != null) {
			feedback.restart(reshapes);
		}
	}

	/** The programs of a pack are gone, and whichever comes next may get their numbers. */
	public void forgetPrograms() {
		programs.clear();
	}

	/**
	 * Draws the listed meshes, near ones first. Either at once, or first the depth and then the colors of what is in front, see
	 * docs/PROOF.md, lemma 10. The other parameters are for those who find out what is hidden.
	 */
	public void drawVisible(Ways ways, Matrix4f view, Matrix4f projection, Vec3 camera, int depth, int width,
			int height, boolean isStill, Vector2f shift) {
		var lot = nextLot();
		var draws = lot.draws;
		if (isWhole) {
			draws.beginWhole(view, projection, camera);
		} else {
			draws.begin(view, projection, camera);
		}
		if (feedback != null && !isStill) {
			var straight = PackPainter.shifted(projection, shift);
			unmoved = straight.mul(view, new Matrix4f());
			perBlock = PackSource.shiftPerBlock(straight, width, height);
			draws.allow(feedback);
		}
		drawVisible(ways, draws, lot, view, projection, camera);
		unmoved = null;
	}

	private void drawVisible(Ways ways, FarDraws draws, Lot lot, Matrix4f view, Matrix4f projection, Vec3 camera) {
		var colored = ways.ofFaces;
		draws.add(FarDraws.Kind.SOLID, terrain);
		if (colored.plants != null) {
			draws.add(FarDraws.Kind.PLANTS, terrain);
		}
		var frame = send(lot);
		if (frame == null) {
			return;
		}
		float seam = draws.seam(projection);
		if (ways.ofDepth == null) {
			draw(draws, frame, colored, camera, seam);
			return;
		}
		trial.look(view);
		boolean isDepthFirst = trial.second();
		if (trial.wantsTime()) {
			stopwatch.start(isDepthFirst);
		}
		if (!isDepthFirst) {
			draw(draws, frame, colored, camera, seam);
		} else {
			drawDepth(draws, frame, ways.ofDepth, camera, seam);
			colorFaster(draws, frame, ways, view, camera, seam);
		}
		stopwatch.stop();
	}

	private void draw(FarDraws draws, GpuBuffer frame, Programs with, Vec3 camera, float seam) {
		draw(draws, FarDraws.Kind.SOLID, frame, with.solid, camera, seam);
		draw(draws, FarDraws.Kind.PLANTS, frame, with.plants, camera, seam);
	}

	private void drawDepth(FarDraws draws, GpuBuffer frame, Programs with, Vec3 camera, float seam) {
		draw(draws, frame, with.hasColors ? with : new Programs(masked(with.solid), masked(with.plants), false), camera, seam);
		GlState._colorMask(15);
	}

	private static IntSupplier masked(IntSupplier bindProgram) {
		return bindProgram == null ? null : () -> {
			int program = bindProgram.getAsInt();
			GlState._colorMask(0);
			return program;
		};
	}

	/** Once the depth is there: either every pixel once, or the faces again. */
	private void colorFaster(FarDraws draws, GpuBuffer frame, Ways ways, Matrix4f view, Vec3 camera, float seam) {
		if (ways.ofPixels == null) {
			drawColors(draws, frame, ways.ofFaces, camera, seam);
			return;
		}
		colorTrial.look(view);
		boolean arePixels = colorTrial.second();
		if (colorTrial.wantsTime()) {
			colorStopwatch.start(arePixels);
		}
		if (arePixels) {
			colorPixels(draws, ways.ofPixels, camera, seam);
		} else {
			drawColors(draws, frame, ways.ofFaces, camera, seam);
		}
		colorStopwatch.stop();
	}

	/** The same faces once more. Whatever is not in front has another depth. */
	private void drawColors(FarDraws draws, GpuBuffer frame, Programs with, Vec3 camera, float seam) {
		draw(draws, frame, new Programs(keepingDepth(with.solid), keepingDepth(with.plants), true), camera, seam);
		GlState._depthMask(true);
		GlState._depthFunc(GL11C.GL_LEQUAL);
	}

	private static IntSupplier keepingDepth(IntSupplier bindProgram) {
		return bindProgram == null ? null : () -> {
			int program = bindProgram.getAsInt();
			GlState._depthMask(false);
			GlState._depthFunc(GL11C.GL_EQUAL);
			return program;
		};
	}

	private void colorPixels(FarDraws draws, Programs with, Vec3 camera, float seam) {
		if (nothing == 0) {
			nothing = GlState._glGenVertexArrays();
		}
		GlState._disableDepthTest();
		for (var bindProgram : new IntSupplier[] {with.solid, with.plants}) {
			if (bindProgram != null) {
				bind(draws, bindProgram, camera, seam);
				GlState._glBindVertexArray(nothing);
				GL11C.glDrawArrays(GL11C.GL_TRIANGLES, 0, 3);
			}
		}
		GlState._enableDepthTest();
	}

	/**
	 * Draws them into a map of shadows, those that matter for it.
	 *
	 * @param cutEnd as in {@link #drawAll}, because a shadow has to be off by as much as what it falls on
	 */
	public void drawForLight(IntSupplier bindProgram, Matrix4f view, Matrix4f projection, Vec3 camera, FarLight light, float cutEnd) {
		var lot = nextLot();
		var draws = lot.draws;
		draws.begin(view, projection, camera);
		draws.cutUpTo(cutEnd);
		draws.add(terrain, light);
		var frame = send(lot);
		if (frame != null) {
			draw(draws, FarDraws.Kind.SOLID, frame, () -> {
				int program = bindProgram.getAsInt();
				var known = programs.computeIfAbsent(program, Program::of);
				known.set("damascium_Reach", light.reach);
				known.set("damascium_CutEnd", cutEnd);
				return program;
			}, camera, 0);
		}
	}

	/**
	 * Draws the listed meshes as they are, for what blends.
	 *
	 * @param cutEnd up to how many blocks away {@link #cutInputs} draws faces in parts, 0 for any other program
	 */
	public void drawAll(IntSupplier bindProgram, Matrix4f view, Matrix4f projection, Vec3 camera, float cutEnd) {
		var lot = nextLot();
		var draws = lot.draws;
		draws.beginWhole(view, projection, camera);
		if (feedback != null) {
			draws.allow(feedback);
		}
		draws.cutUpTo(cutEnd);
		draws.add(FarDraws.Kind.SOLID, terrain);
		var frame = send(lot);
		if (frame != null) {
			draw(draws, FarDraws.Kind.SOLID, frame, () -> {
				int program = bindProgram.getAsInt();
				programs.computeIfAbsent(program, Program::of).set("damascium_CutEnd", cutEnd);
				return program;
			}, camera, 0);
		}
	}

	private Lot nextLot() {
		if (used == lots.size()) {
			lots.add(new Lot(new FarDraws(sight),
					new FrameMemory("Damascium far draws of a pack", Game.USAGE_DRAWS | GpuBuffer.USAGE_VERTEX)));
		}
		var lot = lots.get(used++);
		lot.draws.end();
		return lot;
	}

	/** @return null if there is nothing to draw */
	private GpuBuffer send(Lot lot) {
		terrain.flush();
		if (lot.draws.isEmpty()) {
			return null;
		}
		var frame = lot.memory.next(lot.draws.bytes());
		try (var mapped = Game.map(frame)) {
			lot.draws.write(MemoryUtil.memAddress(mapped.data()));
		}
		return frame;
	}

	private void draw(FarDraws draws, FarDraws.Kind kind, GpuBuffer frame, IntSupplier bindProgram, Vec3 camera, float seam) {
		if (bindProgram == null || draws.length(kind) == 0) {
			return;
		}
		var program = bind(draws, bindProgram, camera, seam);
		if (unmoved != null) {
			feedback.ask(program, kind == FarDraws.Kind.PLANTS ? Layer.CUTOUT : Layer.SOLID, unmoved, perBlock);
		}
		var order = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
		var indices = order.getBuffer(6 * QuadLists.CHUNK);
		DirectDraws.draw(frame, 0, frame.slice(draws.start(kind), draws.length(kind)), indices, order.type());
	}

	private Program bind(FarDraws draws, IntSupplier bindProgram, Vec3 camera, float seam) {
		var program = programs.computeIfAbsent(bindProgram.getAsInt(), Program::of);
		describe(program, camera, seam, draws.fine());
		bind(0, terrain.places());
		bind(1, terrain.looks());
		bind(2, terrain.nearTable());
		bind(3, terrain.owners().places());
		bind(4, terrain.textures());
		bind(5, terrain.owners().owners());
		return program;
	}

	/** @param at counted from the first binding for terrain, see farpack.glsl and pattern.glsl */
	private static void bind(int at, GpuBuffer buffer) {
		GL30C.glBindBufferBase(GL43C.GL_SHADER_STORAGE_BUFFER, TerrainPasses.FIRST_STORAGE + at, DirectDraws.handle(buffer));
	}

	private void describe(Program program, Vec3 camera, float seam, float fine) {
		var settings = Settings.get();
		int x = (int) Math.floor(camera.x);
		int y = (int) Math.floor(camera.y);
		int z = (int) Math.floor(camera.z);
		program.set("damascium_CameraBlock", x, y, z);
		program.set("damascium_CameraOffset", (float) (camera.x - x), (float) (camera.y - y), (float) (camera.z - z));
		var near = terrain.near();
		program.set("damascium_NearStart", near.x, near.y, near.z, near.side);
		program.set("damascium_NearHeight", near.height);
		program.set("damascium_IsTextured", settings.horizonTextures ? 1 : 0);
		program.set("damascium_Seam", seam);
		program.set("damascium_Fine", fine);
		FarLook.grade(settings, sight.nearBlocks(), numbers);
		program.set("damascium_Grade", numbers);
		FarLook.water(settings, numbers);
		program.set("damascium_Water", numbers[0], numbers[1]);
		for (int size = 0; size < FarLook.WAVES; size++) {
			FarLook.wave(settings, sight.isPaused(), size, camera, numbers);
			program.set("damascium_Wave" + size, numbers);
		}
	}
}
