package de.raindancer118.damascium.engine;

import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.shading.Shading;
import de.raindancer118.damascium.shading.TerrainPasses;
import java.util.List;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.slf4j.LoggerFactory;

/** Renders the terrain of one world instead of Minecraft: {@link Landscape} has the sections built, {@link Card} keeps them and decides what to draw. */
public final class Engine extends Landscape {
	private static Boolean supported;
	private static Engine current;
	/** Counts up whenever holes in textures move. */
	private static int holes;

	private final LevelRenderer renderer;
	private final Card card;
	/** Of the shader pack in use, or null. */
	private final TerrainPasses passes;
	private final int passesVersion;
	private final Clouds clouds = new Clouds();
	private int seenHoles;
	private boolean full;

	private Engine(ClientLevel level, LevelRenderer renderer, int distance, TerrainPasses passes) {
		// With a pack, everything throws shadows into the picture
		super(level, new Grid(distance, level.getMinSection(), level.getSectionsCount()), Style.of(passes), passes != null);
		this.renderer = renderer;
		this.passes = passes;
		passesVersion = passes == null ? 0 : passes.version();
		Traits.forget(passes);
		card = Abilities.OLD ? new OldCard(grid) : new Gpu(grid, passes);
	}

	/** @return null if the graphics card lacks something or the player wants it that way, then Minecraft keeps rendering itself */
	public static Engine create(ClientLevel level, LevelRenderer renderer, int distance) {
		if (supported == null) {
			supported = !Abilities.OLD || OldCard.supported();
		}
		if (!supported || !Settings.get().renderer) {
			return null;
		}
		// A shader pack replaces those of a resource pack, too
		var passes = passes();
		return passes == null && (Replaced.terrain() || Shading.isOn()) ? null : new Engine(level, renderer, distance, passes);
	}

	/** @return whether there is no engine because of a resource pack, but a shader pack was turned on since */
	public static boolean isMissing() {
		return Replaced.terrain() && Settings.get().renderer && Boolean.TRUE.equals(supported) && passes() != null;
	}

	/** Tells shader packs how the terrain is drawn. Happens by itself with the first world, but they may want to know before. */
	public static void introduce() {
		if (Settings.get().renderer && Gpu.supportsPacks()) {
			PackPainter.introduce();
		}
	}

	private static TerrainPasses passes() {
		if (!Gpu.supportsPacks()) {
			return null;
		}
		PackPainter.introduce();
		return TerrainPasses.current();
	}

	/** @return whether another shader pack, or none, needs other meshes. Then there has to be a new engine. */
	public boolean isOutdated() {
		var now = passes();
		return full || now != passes || now != null && now.version() != passesVersion;
	}

	/** @return the one of the world the player is in, or null if Minecraft draws it */
	public static Engine current() {
		return current;
	}

	public static void show(Engine engine) {
		current = engine;
	}

	/** Other blocks may be visible through a texture now. */
	public static void texturesChanged() {
		holes++;
	}

	/** Frees what closed engines left for the next one. */
	public static void tidy() {
		Buffer.deleteLeft();
	}

	@Override
	public void close() {
		super.close();
		card.delete();
		clouds.delete();
	}

	@Override
	void store(Section section, Mesh mesh) {
		if (mesh.total > 0 && !card.store(section, mesh)) {
			giveUp();
			mesh = new Mesh();
			section.take(mesh);
		}
		// Also for empty ones: the draw list may still contain the slot for a frame
		card.describe(section, mesh);
		if (mesh.globalBlockEntities.length > 0) {
			renderer.updateGlobalBlockEntities(List.of(), List.of(mesh.globalBlockEntities));
		}
	}

	/** There is more terrain than the shaders can reach. From the next frame on Minecraft draws it. */
	private void giveUp() {
		if (full) {
			return;
		}
		full = true;
		supported = false;
		LoggerFactory.getLogger("Damascium").error("This graphics card cannot take more than {} faces, Minecraft draws the terrain until the next start. A lower render distance helps",
			String.format("%,d", card.quads()));
		if (passes != null) {
			TerrainPasses.withdraw();
		}
	}

	@Override
	void release(Section section) {
		if (section.globalBlockEntities.length > 0) {
			renderer.updateGlobalBlockEntities(List.of(section.globalBlockEntities), List.of());
		}
		super.release(section);
	}

	@Override
	void free(Section section) {
		card.free(section);
	}

	@Override
	void replace(Section section, int[] quads, int[] marks) {
		card.replace(section.base + section.opaque, quads, marks);
	}

	@Override
	int[] marks(Section section) {
		return section.sortableMarks;
	}

	@Override
	void choose(Reach.Result reach, byte[] content) {
		card.choose(reach, content, sections);
	}

	@Override
	boolean isInView(Section section) {
		return card.isInView(section);
	}

	@Override
	boolean isBuildable(LevelChunk[] chunks, boolean first) {
		return Edges.isBuildable(i -> chunks[i] != null);
	}

	@Override
	boolean isLit(Section section) {
		return level.getLightEngine().lightOnInSection(SectionPos.of(section.x, section.y, section.z));
	}

	public void draw(RenderType type, Matrix4f view, Matrix4f projection, double x, double y, double z) {
		if (reach == null) {
			return;
		}
		var position = new Vec3(x, y, z);
		int layer = Layer.of(type);
		if (passes != null && passes.isShadow()) {
			((Gpu) card).drawShadow(layer, view, projection, position, picture);
			return;
		}
		if (layer == Layer.SOLID) {
			if (seenHoles != holes) {
				seenHoles = holes;
				card.texturesChanged();
			}
			card.look(view, projection, position);
			listNew();
			card.drawOpaque(view, projection, position);
		} else if (layer == Layer.CUTOUT) {
			card.drawLeftovers(view, projection, position);
		} else if (layer >= Layer.OPAQUE) {
			card.drawBlended(type, layer, view, projection, position);
		}
	}

	/** @return false if Minecraft has to draw them */
	public boolean drawClouds(Matrix4f view, Matrix4f projection, Vec3 camera, float height, double ticks, Vec3 color, CloudStatus status) {
		return !Mesher.MINECRAFTS_WAY && clouds.draw(view, projection, camera, height, ticks, color, status);
	}

	public int drawnSections() {
		return card.opaqueCount;
	}

	public String statistics() {
		return String.format("Damascium C: %d/%d %s, %,d quads, %d MB", drawnSections(), slots(), progress(), card.quads(), card.bytes() >> 20);
	}
}
