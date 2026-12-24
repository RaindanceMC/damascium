package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.systems.RenderSystem;
import de.raindancer118.damascium.shading.SkyProof;
import de.raindancer118.damascium.shading.TerrainPasses;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ChunkTrackingView;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL32C;
import org.lwjgl.opengl.GL42C;
import org.lwjgl.opengl.GL43C;
import org.lwjgl.opengl.GL45C;

/**
 * The count of docs/PROOF.md: draws every quad of every section in reach without any test into a picture of its own, and lets
 * the graphics card count the pixels in which the real one differs in any bit of color or depth. With a shader pack it counts the
 * pixels in which any quad would be nearer than what is there.
 */
public final class Proof {
	/** Also builds what nobody can see, and counts the pixels of the shadow map in which any of it would be nearer to the light. */
	public static final boolean SHADOW = "shadow".equals(System.getProperty("duel.proof"));
	private static final int CHUNK = 1 << 16;
	/** Never longer than what the pattern of indices is good for */
	private static final int SHORT = 256;
	private static final Map<Integer, Section> SECTIONS = new HashMap<>();
	/** How many quads of the translucent layer, by slot */
	private static final Map<Integer, Integer> WATER = new HashMap<>();
	private static final Map<String, String> MESHES = new TreeMap<>();
	private static final StringBuilder NOTES = new StringBuilder();
	private static int[] order = {};
	private static Buffer list;
	private static Buffer result;
	private static Program compare;
	/** The complete picture, and the complete one with the sections drawn in the opposite order. */
	private static final Picture FULL = new Picture();
	private static final Picture BACKWARDS = new Picture();
	private static int width;
	private static int height;
	private static int frames;
	private static int repeated;
	private static int untested;
	private static int badFrames;
	private static long missing;
	private static long extra;
	private static long ties;
	private static long orderTies;
	private static long orderFrames;
	private static long quadsTested;
	private static long flaws;
	private static int flawedFrames;
	private static int noted;
	private static boolean isEarly;
	private static int shadowFrames;
	private static long shadowSections;
	private static long shadowQuads;
	private static long shadowMissing;
	private static long shadowLeft;
	private static final Set<Integer> SHADING = new HashSet<>();

	private Proof() {}

	public static void stored(Object section, Object mesh) {
		int slot = ((Section) section).slot;
		SECTIONS.put(slot, (Section) section);
		WATER.put(slot, ((Mesh) mesh).counts[Mesh.TRANSLUCENT]);
	}

	/** A fingerprint per section, to compare what two versions build. */
	public static void built(Object section, Object mesh) {
		var at = (Section) section;
		var built = (Mesh) mesh;
		var quads = built.quads.asIntBuffer();
		int[] hashes = new int[4];
		int blended = 0;
		for (int quad = 0; quad < built.total; quad++) {
			int hash = 1;
			for (int i = 0; i < Quads.INTS; i++) {
				int value = quads.get(quad * Quads.INTS + i);
				hash = 31 * hash + value;
				if (quad < built.opaque()) {
					int kind = (i & 3) == 1 ? 3 : (i & 3) == 2 ? 1 : 0;
					hashes[kind] = 31 * hashes[kind] + (kind == 3 ? value >>> 16 : value);
					hashes[0] = kind == 3 ? 31 * hashes[0] + (value & 0xFFFF) : hashes[0];
				}
			}
			// Their order depends on where the camera was
			blended += quad < built.opaque() ? 0 : hash * hash;
		}
		for (int i = 0; i < 2 * built.opaque(); i++) {
			hashes[2] = 31 * hashes[2] + built.boxes.asIntBuffer().get(i);
		}
		MESHES.put(String.format("%d %d %d", at.x, at.y, at.z),
				String.format("shape %08x color %08x boxes %08x light %08x blended %08x counts %s low %x high %x sight %x", hashes[0],
						hashes[1], hashes[2], hashes[3], blended, Arrays.toString(built.counts).replace(" ", ""), built.low, built.high,
						built.sight));
	}

	private static int seen;

	/** What the culling had to do and what came of it. */
	public static void numbers(Object gpu) {
		if (++seen % 500 != 0) {
			return;
		}
		try {
			int[] head = new int[7 * QuadLists.COUNTER_BYTES / 4];
			GL45C.glGetNamedBufferSubData(((Buffer) get(get(gpu, "last"), "frame")).id(), 0, head);
			System.out.printf("NUMBERS sections %d, blocks %,d, drawn before %,d, new %,d%n", ((int[]) get(gpu, "listed")).length, head[3],
					total(head, 0), total(head, Layer.OPAQUE));
		} catch (ReflectiveOperationException failure) {
			throw new IllegalStateException(failure);
		}
	}

	private static int total(int[] head, int from) {
		return IntStream.range(from, from + Layer.OPAQUE).map(kind -> head[(kind + 1) * QuadLists.COUNTER_BYTES / 4]).sum();
	}

	public static List<String> meshes() {
		return MESHES.entrySet().stream().map(entry -> entry.getKey() + ": " + entry.getValue()).toList();
	}

	/** How to draw a quad once more to find out whether it is the one in a pixel. */
	private enum Way { TESTED, FILLED, IN_VIEW }

	private static final class Picture {
		int id;
		int color;
		int depth;

		/** The real one from before the terrain. */
		void copy() {
			var target = Minecraft.getInstance().getMainRenderTarget();
			GL45C.glDeleteFramebuffers(id);
			GL11C.glDeleteTextures(new int[] {color, depth});
			id = GL45C.glCreateFramebuffers();
			color = texture(target.getColorTextureId(), GL30C.GL_COLOR_ATTACHMENT0);
			depth = texture(target.getDepthTextureId(), GL30C.GL_DEPTH_ATTACHMENT);
			GL45C.glBlitNamedFramebuffer(target.frameBufferId, id, 0, 0, target.width, target.height, 0, 0, target.width, target.height,
					GL11C.GL_COLOR_BUFFER_BIT | GL11C.GL_DEPTH_BUFFER_BIT, GL11C.GL_NEAREST);
		}

		/** Same format as Minecraft's own. */
		private int texture(int like, int attachment) {
			int format = GL45C.glGetTextureLevelParameteri(like, 0, GL11C.GL_TEXTURE_INTERNAL_FORMAT);
			int texture = GL45C.glCreateTextures(GL11C.GL_TEXTURE_2D);
			GL45C.glTextureStorage2D(texture, 1, format == GL11C.GL_DEPTH_COMPONENT ? GL45C.GL_DEPTH_COMPONENT24 : format, width, height);
			GL45C.glNamedFramebufferTexture(id, attachment, texture, 0);
			return texture;
		}
	}

	public static void begin(Object gpu) {
		if (pack(gpu) != null) {
			isEarly = isEarly(gpu);
			SkyProof.beforeColors(isEarly);
			return;
		}
		var target = Minecraft.getInstance().getMainRenderTarget();
		width = target.width;
		height = target.height;
		FULL.copy();
		BACKWARDS.copy();
	}

	public static void end(Object gpu, Matrix4f view, Matrix4f projection, Vec3 camera) {
		try {
			if (pack(gpu) == null) {
				check((ComputeRenderer) gpu, view, projection, camera);
			} else {
				frames++;
				SkyProof.afterColors(isEarly);
				checkPacked((ComputeRenderer) gpu, 0, Layer.OPAQUE, view, projection, camera);
			}
		} catch (ReflectiveOperationException failure) {
			throw new IllegalStateException(failure);
		}
	}

	/** After the water was drawn with a shader pack */
	public static void endBlended(Object gpu, Matrix4f view, Matrix4f projection, Vec3 camera) {
		if (pack(gpu) == null) {
			return;
		}
		try {
			checkPacked((ComputeRenderer) gpu, Layer.TRANSLUCENT, Layer.TRANSLUCENT + 1, view, projection, camera);
		} catch (ReflectiveOperationException failure) {
			throw new IllegalStateException(failure);
		}
	}

	/** @return whether only the colors of the terrain are left to draw */
	private static boolean isEarly(Object gpu) {
		try {
			return (boolean) get(gpu, "isChosen") && get(gpu, "step") == PackPainter.Step.DEPTH;
		} catch (ReflectiveOperationException renamed) {
			throw new IllegalStateException(renamed);
		}
	}

	private static PackPainter pack(Object gpu) {
		try {
			return (PackPainter) get(gpu, "pack");
		} catch (ReflectiveOperationException failure) {
			throw new IllegalStateException(failure);
		}
	}

	/**
	 * A pack paints into textures of its own, and whatever it likes. But its programs put a corner into the same place every time, so
	 * no quad of all sections in reach may be in front of what is there. Every pixel in which one is counts as missing.
	 */
	private static void checkPacked(ComputeRenderer gpu, int from, int to, Matrix4f view, Matrix4f projection, Vec3 camera)
			throws ReflectiveOperationException {
		if (list == null) {
			list = new Buffer(1 << 20);
		}
		order = sections(gpu, from < Layer.OPAQUE ? "listed" : "listedBlended");
		var pack = pack(gpu);
		Method bind = ComputeRenderer.class.getDeclaredMethod("bindPacked", Program.class);
		bind.setAccessible(true);
		int query = GL15C.glGenQueries();
		long before = missing;
		for (int layer = from; layer < to; layer++) {
			var program = pack.begin(layer, PackPainter.Step.BOTH, view, projection, camera);
			int[] quads = quads(order, layer);
			if (program != null && quads.length > 0) {
				bind.invoke(gpu, program);
				if (layer < Layer.OPAQUE) {
					program.set("damascium_Changed", 0);
					list.ensure(4L * quads.length, false);
					list.write(quads);
					list.bindStorage(TerrainPasses.FIRST_STORAGE + 3);
				}
				RenderSystem.colorMask(false, false, false, false);
				RenderSystem.depthMask(false);
				RenderSystem.depthFunc(GL11C.GL_LESS);
				quadsTested += quads.length;
				GL15C.glBeginQuery(GL15C.GL_SAMPLES_PASSED, query);
				if (layer < Layer.OPAQUE) {
					for (int first = 0; first < quads.length; first += CHUNK) {
						GL32C.glDrawElementsBaseVertex(GL11C.GL_TRIANGLES, 6 * Math.min(CHUNK, quads.length - first), GL11C.GL_UNSIGNED_INT,
								0, 4 * first);
					}
				} else {
					for (int first = 0; first < quads.length;) {
						int count = 1;
						while (first + count < quads.length && quads[first + count] == quads[first] + count && count < SHORT) {
							count++;
						}
						GL32C.glDrawElementsBaseVertex(GL11C.GL_TRIANGLES, 6 * count, GL11C.GL_UNSIGNED_INT, 0, 4 * quads[first]);
						first += count;
					}
				}
				GL15C.glEndQuery(GL15C.GL_SAMPLES_PASSED);
				int holes = GL15C.glGetQueryObjecti(query, GL15C.GL_QUERY_RESULT);
				missing += holes;
				if (holes > 0 && noted++ < 12) {
					NOTES.append(String.format("%n   frame %d: %d missing in layer %d, sections in reach %d", frames, holes, layer,
							order.length));
				}
				RenderSystem.depthFunc(GL11C.GL_LEQUAL);
			}
			pack.end(layer);
		}
		GL15C.glDeleteQueries(query);
		badFrames += missing > before ? 1 : 0;
		width = pack.passes.width();
		height = pack.passes.height();
		TerrainRenderer.release();
	}

	/**
	 * Lemma 38: whatever is left out is behind something else for the light, so drawing it would not change a single pixel. That also goes
	 * for
	 * the sides of those that are on the map, if the light does not fall on them.
	 */
	public static void shadow(Object of, int layer, Matrix4f view, Matrix4f projection, Vec3 camera) {
		var gpu = (ComputeRenderer) of;
		var pack = pack(gpu);
		if (layer == Layer.TRIPWIRE || pack.passes.everyShadow()) {
			return;
		}
		try {
			boolean water = layer == Layer.TRANSLUCENT;
			var homes = (int[]) get(get(gpu, water ? "blendedCasters" : "casters"), "entries");
			var thrown = Arrays.stream(homes).map(ShadowCasters::home).boxed().collect(Collectors.toSet());
			float reach = pack.passes.shadowReach() < 0 ? 1E9F : pack.passes.shadowReach();
			// Those of an engine before this one do not count
			var living = (SectionIds) get(gpu, "homes");
			SECTIONS.values().removeIf(section -> section.home >= living.most() || section.home < 0 || living.at(section.home) != section);
			// Sections still come in while the search stays the same
			if (layer == Layer.SOLID) {
				shading((Reach.Result) get(engine(), "reach"), pack.passes.lightDirection());
			}
			int[] all = SECTIONS.values().stream()
					.filter(section -> section.total > 0 && SHADING.contains(section.slot) && isClose(section, reach, camera))
					.mapToInt(section -> section.slot).toArray();
			shadowFrames += layer == Layer.SOLID ? 1 : 0;
			shadowSections += layer == Layer.SOLID ? all.length : 0;
			shadowLeft += layer == Layer.SOLID ? Arrays.stream(all).filter(slot -> !thrown.contains(SECTIONS.get(slot).home)).count() : 0;
			int[] quads = quads(all, layer);
			shadowQuads += quads.length;
			int holes = nearer(gpu, layer, quads, view, projection, camera);
			shadowMissing += holes;
			if (holes > 0 && noted++ < 12) {
				NOTES.append(String.format("%n   shadow of frame %d: %d nearer in layer %d, from", shadowFrames, holes, layer));
				Arrays.stream(all).filter(slot -> nearer(gpu, layer, quads(new int[] {slot}, layer), view, projection, camera) > 0).limit(4)
						.mapToObj(SECTIONS::get)
						.forEach(section -> NOTES.append(String.format(" %d/%d/%d %s", section.x, section.y, section.z,
								thrown.contains(section.home) ? "drawn" : "left out")));
				NOTES.append(String.format(", camera %s, light %s", camera, pack.passes.lightDirection()));
			}
		} catch (ReflectiveOperationException failure) {
			throw new IllegalStateException(failure);
		}
	}

	/** Slots of sections from which every line of light goes through or close by something in sight */
	private static void shading(Reach.Result reach, Vector3f light) {
		SHADING.clear();
		var seen = SECTIONS.values().stream().filter(section -> reach.isVisible(section.slot)).toList();
		for (var section : SECTIONS.values()) {
			if (section.total > 0 && seen.stream().anyMatch(other -> isAbove(section, other, light))) {
				SHADING.add(section.slot);
			}
		}
		if (SHADING.isEmpty() && noted++ < 12) {
			NOTES.append(String.format("%n   nothing to check in frame %d: %d sections, %d of them in sight, light %s", shadowFrames,
					SECTIONS.size(), seen.size(), light));
		}
	}

	private static boolean isAbove(Section section, Section seen, Vector3f light) {
		float least = 0;
		float most = Float.MAX_VALUE;
		for (int axis = 0; axis < 3; axis++) {
			int away = 16 * (axis == 0 ? section.x - seen.x : axis == 1 ? section.y - seen.y : section.z - seen.z);
			float speed = light.get(axis);
			if (speed == 0) {
				if (Math.abs(away) > 8) {
					return false;
				}
				continue;
			}
			least = Math.max(least, Math.min((away - 8) / speed, (away + 8) / speed));
			most = Math.min(most, Math.max((away - 8) / speed, (away + 8) / speed));
		}
		return least <= most;
	}

	private static boolean isClose(Section section, float reach, Vec3 camera) {
		double x = section.x * 16 - camera.x;
		double y = section.y * 16 - camera.y;
		double z = section.z * 16 - camera.z;
		return Math.max(x, Math.max(y, z)) - 1.125 < reach && Math.min(x, Math.min(y, z)) + 17.125 > -reach;
	}

	/** @return in how many pixels one of these quads is in front of what is there */
	private static int nearer(ComputeRenderer gpu, int layer, int[] quads, Matrix4f view, Matrix4f projection, Vec3 camera) {
		if (quads.length == 0) {
			return 0;
		}
		if (list == null) {
			list = new Buffer(1 << 20);
		}
		int query = GL15C.glGenQueries();
		int holes = 0;
		var pack = pack(gpu);
		var program = pack.begin(layer, PackPainter.Step.BOTH, view, projection, camera);
		if (program != null) {
			try {
				Method bind = ComputeRenderer.class.getDeclaredMethod("bindPacked", Program.class);
				bind.setAccessible(true);
				bind.invoke(gpu, program);
			} catch (ReflectiveOperationException renamed) {
				throw new IllegalStateException(renamed);
			}
			list.ensure(4L * quads.length, false);
			list.write(quads);
			list.bindStorage(TerrainPasses.FIRST_STORAGE + 3);
			RenderSystem.colorMask(false, false, false, false);
			RenderSystem.depthMask(false);
			RenderSystem.depthFunc(GL11C.GL_LESS);
			GL15C.glBeginQuery(GL15C.GL_SAMPLES_PASSED, query);
			for (int first = 0; first < quads.length;) {
				int count = 1;
				while (first + count < quads.length && quads[first + count] == quads[first] + count && count < SHORT) {
					count++;
				}
				GL32C.glDrawElementsBaseVertex(GL11C.GL_TRIANGLES, 6 * count, GL11C.GL_UNSIGNED_INT, 0, 4 * quads[first]);
				first += count;
			}
			GL15C.glEndQuery(GL15C.GL_SAMPLES_PASSED);
			holes = GL15C.glGetQueryObjecti(query, GL15C.GL_QUERY_RESULT);
			RenderSystem.depthFunc(GL11C.GL_LEQUAL);
			RenderSystem.depthMask(true);
			RenderSystem.colorMask(true, true, true, true);
		}
		pack.end(layer);
		TerrainRenderer.release();
		GL15C.glDeleteQueries(query);
		return holes;
	}

	private static int[] sections(ComputeRenderer gpu, String listed) throws ReflectiveOperationException {
		if (!System.getProperty("duel.proof").equals("all")) {
			var homes = (SectionIds) get(gpu, "homes");
			return Arrays.stream((int[]) get(gpu, listed)).mapToObj(homes::at).filter(Objects::nonNull).mapToInt(section -> section.slot)
					.toArray();
		}
		int distance = Minecraft.getInstance().options.getEffectiveRenderDistance();
		var reach = (Reach.Result) get(engine(), "reach");
		return SECTIONS.values().stream().filter(
				section -> section.total > 0 && ChunkTrackingView.isInViewDistance(reach.x(), reach.z(), distance, section.x, section.z))
				.mapToInt(section -> section.slot).toArray();
	}

	private static void check(ComputeRenderer gpu, Matrix4f view, Matrix4f projection, Vec3 camera) throws ReflectiveOperationException {
		if (list == null) {
			list = new Buffer(1 << 20);
			result = new Buffer(28);
			compare = Program.compute("compare");
		}
		order = sections(gpu, "listed");
		var target = Minecraft.getInstance().getMainRenderTarget();
		draw(gpu, FULL, order, view, projection, camera);
		int[] counted = compare(target.getColorTextureId(), target.getDepthTextureId());
		frames++;
		if (frames % 8 == 1) {
			int[] backwards = new int[order.length];
			for (int i = 0; i < order.length; i++) {
				backwards[i] = order[order.length - 1 - i];
			}
			draw(gpu, BACKWARDS, backwards, view, projection, camera);
			orderTies += compare(BACKWARDS.color, BACKWARDS.depth)[2];
			orderFrames++;
		} else {
			// The very same once more. Where even that differs, the driver does not draw the same thing twice
			draw(gpu, BACKWARDS, order, view, projection, camera);
			int[] again = compare(BACKWARDS.color, BACKWARDS.depth);
			flaws += again[0] + again[1] + again[2];
			flawedFrames += again[0] + again[1] + again[2] > 0 ? 1 : 0;
		}
		if (counted[2] > 0 && (frames % 40 == 3) && NOTES.length() < 3000) {
			explain(gpu, counted[4] & 0xFFFF, counted[4] >>> 16, view, projection, camera);
		}
		TerrainRenderer.release();
		boolean again = (boolean) get(gpu, "repeated");
		boolean direct = (boolean) get(gpu, "direct");
		repeated += again ? 1 : 0;
		untested += direct ? 1 : 0;
		missing += counted[0];
		extra += counted[1];
		ties += counted[2];
		if (counted[0] + counted[1] > 0) {
			badFrames++;
			if (noted++ < 12) {
				explain(gpu, counted[3] & 0xFFFF, counted[3] >>> 16, view, projection, camera);
				NOTES.append(String.format(
						"%n   frame %d: %d missing, %d extra, one at %d %d, depth %.9f instead of %.9f, %s, sections in reach %d", frames,
						counted[0], counted[1], counted[3] & 0xFFFF, counted[3] >>> 16, Float.intBitsToFloat(counted[5]),
						Float.intBitsToFloat(counted[6]), again ? "repeated" : direct ? "in view" : "tested", order.length));
			}
		}
	}

	private static void draw(ComputeRenderer gpu, Picture picture, int[] sections, Matrix4f view, Matrix4f projection, Vec3 camera)
			throws ReflectiveOperationException {
		var programs = (Program[]) get(gpu, "opaque");
		Method prepare = TerrainRenderer.class.getDeclaredMethod("prepare", Program.class, Matrix4f.class, Matrix4f.class, Vec3.class);
		prepare.setAccessible(true);
		RenderType[] types = {RenderType.solid(), RenderType.cutoutMipped(), RenderType.cutout()};
		for (int layer = 0; layer < Layer.OPAQUE; layer++) {
			int[] quads = quads(sections, layer);
			quadsTested += picture == FULL ? quads.length : 0;
			list.ensure(4L * quads.length, false);
			list.write(quads);
			types[layer].setupRenderState();
			prepare.invoke(gpu, programs[layer], view, projection, camera);
			((CornerViews) get(gpu, "corners")).buffer.bindStorage(0);
			((Buffer) get(gpu, "blocks")).bindStorage(1);
			list.bindStorage(2);
			TerrainRenderer.bindVertexArray((int) get(gpu, "listArray"));
			GL30C.glBindFramebuffer(GL30C.GL_FRAMEBUFFER, picture.id);
			for (int first = 0; first < quads.length; first += CHUNK) {
				GL32C.glDrawElementsBaseVertex(GL11C.GL_TRIANGLES, 6 * Math.min(CHUNK, quads.length - first), GL11C.GL_UNSIGNED_INT, 0,
						4 * first);
			}
			types[layer].clearRenderState();
			GL30C.glBindFramebuffer(GL30C.GL_FRAMEBUFFER, Minecraft.getInstance().getMainRenderTarget().frameBufferId);
		}
	}

	/** Names all quads that are nearest in a pixel. */
	private static void explain(ComputeRenderer gpu, int x, int y, Matrix4f view, Matrix4f projection, Vec3 camera)
			throws ReflectiveOperationException {
		int[] color = new int[1];
		int[] full = new int[1];
		GL45C.glGetTextureSubImage(Minecraft.getInstance().getMainRenderTarget().getColorTextureId(), 0, x, y, 0, 1, 1, 1, GL11C.GL_RGBA,
				GL11C.GL_UNSIGNED_BYTE, color);
		GL45C.glGetTextureSubImage(FULL.color, 0, x, y, 0, 1, 1, 1, GL11C.GL_RGBA, GL11C.GL_UNSIGNED_BYTE, full);
		NOTES.append(String.format("%n   at %d %d, %08x instead of %08x", x, y, color[0], full[0]));
		name(gpu, x, y, FULL.id, Way.TESTED, view, projection, camera);
		int real = Minecraft.getInstance().getMainRenderTarget().frameBufferId;
		NOTES.append("\n      where the real picture has");
		name(gpu, x, y, real, Way.TESTED, view, projection, camera);
		NOTES.append("\n      and drawn the way without a test");
		name(gpu, x, y, real, Way.IN_VIEW, view, projection, camera);
		NOTES.append("\n      and with all holes filled");
		name(gpu, x, y, real, Way.FILLED, view, projection, camera);
		var player = Minecraft.getInstance().player;
		NOTES.append(String.format("%n      from %s, yaw %s, pitch %s. Around it", camera, player.getYRot(), player.getXRot()));
		for (int side = 0; side < 4; side++) {
			name(gpu, x + (side == 0 ? 1 : side == 1 ? -1 : 0), y + (side == 2 ? 1 : side == 3 ? -1 : 0), FULL.id, Way.TESTED, view,
					projection, camera);
		}
	}

	/** All quads exactly as deep as the given picture is there. */
	private static void name(ComputeRenderer gpu, int x, int y, int picture, Way way, Matrix4f view, Matrix4f projection, Vec3 camera)
			throws ReflectiveOperationException {
		Method prepare = TerrainRenderer.class.getDeclaredMethod("prepare", Program.class, Matrix4f.class, Matrix4f.class, Vec3.class);
		prepare.setAccessible(true);
		RenderType[] types = {RenderType.solid(), RenderType.cutoutMipped(), RenderType.cutout()};
		int query = GL11C.glGetInteger(GL11C.GL_DEPTH_FUNC);
		int samples = GL15C.glGenQueries();
		for (int layer = 0; layer < Layer.OPAQUE; layer++) {
			int[] quads = quads(order, layer);
			types[layer].setupRenderState();
			var program = switch (way) {
				case TESTED -> ((Program[]) get(gpu, "opaque"))[layer];
				case FILLED -> Program.draw("terrain", "LISTED", layer == Layer.SOLID ? "SINGLE" : "FLOWERS", "OPAQUE");
				case IN_VIEW -> ((Program[]) get(gpu, "plain"))[layer];
			};
			prepare.invoke(gpu, program, view, projection, camera);
			((CornerViews) get(gpu, "corners")).buffer.bindStorage(0);
			((Buffer) get(gpu, "blocks")).bindStorage(1);
			list.bindStorage(2);
			TerrainRenderer.bindVertexArray((int) get(gpu, way == Way.IN_VIEW ? "vertexArray" : "listArray"));
			GL30C.glBindFramebuffer(GL30C.GL_FRAMEBUFFER, picture);
			GL11C.glDepthFunc(GL11C.GL_EQUAL);
			GL11C.glColorMask(false, false, false, false);
			GL11C.glEnable(GL11C.GL_SCISSOR_TEST);
			GL11C.glScissor(x, y, 1, 1);
			name(gpu, quads, 0, quads.length, layer, samples, way);
			GL11C.glDisable(GL11C.GL_SCISSOR_TEST);
			GL11C.glColorMask(true, true, true, true);
			GL11C.glDepthFunc(query);
			types[layer].clearRenderState();
			GL30C.glBindFramebuffer(GL30C.GL_FRAMEBUFFER, Minecraft.getInstance().getMainRenderTarget().frameBufferId);
		}
		GL15C.glDeleteQueries(samples);
	}

	/** As instances of their sections. */
	private static void drawInView(int[] quads, int from, int to) {
		for (int slot : order) {
			var section = SECTIONS.get(slot);
			int first = from;
			while (section != null && first < to && (quads[first] < section.base || quads[first] >= section.base + section.total)) {
				first++;
			}
			int last = first;
			while (section != null && last < to && quads[last] >= section.base && quads[last] < section.base + section.total) {
				last++;
			}
			if (last > first) {
				GL42C.glDrawElementsInstancedBaseVertexBaseInstance(GL11C.GL_TRIANGLES, 6 * (last - first), GL11C.GL_UNSIGNED_INT, 0, 1,
						4 * quads[first], slot);
			}
		}
	}

	private static void name(ComputeRenderer gpu, int[] quads, int from, int to, int layer, int query, Way way)
			throws ReflectiveOperationException {
		if (from == to) {
			return;
		}
		if (way != Way.IN_VIEW) {
			list.write(Arrays.copyOfRange(quads, from, to));
		}
		GL15C.glBeginQuery(GL15C.GL_SAMPLES_PASSED, query);
		if (way == Way.IN_VIEW) {
			drawInView(quads, from, to);
		} else {
			for (int first = 0; first < to - from; first += CHUNK) {
				GL32C.glDrawElementsBaseVertex(GL11C.GL_TRIANGLES, 6 * Math.min(CHUNK, to - from - first), GL11C.GL_UNSIGNED_INT, 0,
						4 * first);
			}
		}
		GL15C.glEndQuery(GL15C.GL_SAMPLES_PASSED);
		if (GL15C.glGetQueryObjecti(query, GL15C.GL_QUERY_RESULT) == 0) {
			return;
		}
		if (to - from > 1) {
			name(gpu, quads, from, (from + to) / 2, layer, query, way);
			name(gpu, quads, (from + to) / 2, to, layer, query, way);
			return;
		}
		int quad = quads[from];
		int[] corners = new int[16];
		GL45C.glGetNamedBufferSubData(((CornerViews) get(gpu, "corners")).buffer.id(), 64L * quad, corners);
		int[] block = new int[4];
		GL45C.glGetNamedBufferSubData(((Buffer) get(gpu, "blocks")).id(), 16L * (quad / 32), block);
		NOTES.append(String.format("%n      layer %d quad %d section %d %d %d:", layer, quad, block[0] >> 4, block[1] >> 4, block[2] >> 4));
		for (int i = 0; i < 4; i++) {
			NOTES.append(String.format(" %.3f/%.3f/%.3f", (corners[4 * i] & 0xFFFF) / 2048.0 - 8, (corners[4 * i] >>> 16) / 2048.0 - 8,
					(corners[4 * i + 1] & 0xFFFF) / 2048.0 - 8));
		}
		NOTES.append(
				String.format(" uv %.5f/%.5f light %x", (corners[3] & 0xFFFF) / 65536.0, (corners[3] >>> 16) / 65536.0, corners[1] >>> 16));
		int[] middle = new int[3];
		for (int axis = 0; axis < 3; axis++) {
			double sum = 0;
			for (int i = 0; i < 4; i++) {
				sum += ((axis == 0 ? corners[4 * i] : axis == 1 ? corners[4 * i] >>> 16 : corners[4 * i + 1]) & 0xFFFF) / 8192.0 - 2;
			}
			middle[axis] = block[axis] + (int) Math.floor(sum);
		}
		for (var at : BlockPos.betweenClosed(middle[0] - 1, middle[1] - 1, middle[2] - 1, middle[0] + 1, middle[1] + 1, middle[2] + 1)) {
			if (at.distManhattan(new BlockPos(middle[0], middle[1], middle[2])) < 2) {
				NOTES.append(String.format(" %s=%s", at.toShortString().replace(" ", ""),
						Minecraft.getInstance().level.getBlockState(at).toString().replaceAll("Block.minecraft:(\\w+).", "$1")));
			}
		}
	}

	/**
	 * @return pixels missing, extra and tied in the given picture compared with the full one, where, one that is tied, and the two depths
	 */
	private static int[] compare(int color, int depth) {
		int[] textures = {color, FULL.color, depth, FULL.depth};
		String[] names = {"ColorA", "ColorB", "DepthA", "DepthB"};
		compare.use();
		for (int i = 0; i < 4; i++) {
			GL45C.glBindTextureUnit(10 + i, textures[i]);
			compare.set(names[i], 10 + i);
		}
		result.clear();
		result.bindStorage(0);
		GL43C.glDispatchCompute((width + 7) / 8, (height + 7) / 8, 1);
		GL42C.glMemoryBarrier(GL42C.GL_BUFFER_UPDATE_BARRIER_BIT);
		int[] counted = new int[7];
		GL45C.glGetNamedBufferSubData(result.id(), 0, counted);
		return counted;
	}

	private static int[] quads(int[] order, int layer) {
		var quads = IntStream.builder();
		for (int slot : order) {
			var section = SECTIONS.get(slot);
			if (section == null) {
				continue;
			}
			boolean water = layer == Layer.TRANSLUCENT;
			int first = section.base + (water ? section.opaque : Arrays.stream(section.layers, 0, layer).sum());
			IntStream.range(first, first + (water ? WATER.get(slot) : section.layers[layer])).forEach(quads);
		}
		return quads.build().toArray();
	}

	private static Engine engine() throws ReflectiveOperationException {
		var renderer = Minecraft.getInstance().levelRenderer;
		for (var field : renderer.getClass().getDeclaredFields()) {
			if (field.getType() == Engine.class) {
				field.setAccessible(true);
				return (Engine) field.get(renderer);
			}
		}
		throw new NoSuchFieldException("Engine");
	}

	private static Object get(Object from, String name) throws ReflectiveOperationException {
		return field(from, name).get(from);
	}

	public static void set(Object to, String name, boolean value) {
		try {
			field(to, name).setBoolean(to, value);
		} catch (ReflectiveOperationException gone) {
			throw new IllegalStateException(gone);
		}
	}

	private static Field field(Object of, String name) throws NoSuchFieldException {
		for (Class<?> type = of.getClass(); type != null; type = type.getSuperclass()) {
			for (var field : type.getDeclaredFields()) {
				if (field.getName().equals(name)) {
					field.setAccessible(true);
					return field;
				}
			}
		}
		throw new NoSuchFieldException(name);
	}

	/** One line for the report, then starts over. */
	public static String result() {
		var text = String.format(
				"proof: %d frames (%d repeated, %d without a test), %,d quads and %,d pixels each | missing %d, extra %d, in %d frames | ties per frame %.0f, from the order alone %.0f | the same picture twice: %d differ, in %d frames",
				frames, repeated, untested, frames == 0 ? 0 : quadsTested / frames, width * height, missing, extra, badFrames,
				(double) ties / Math.max(1, frames), (double) orderTies / Math.max(1, orderFrames), flaws, flawedFrames)
				+ (shadowFrames == 0 ? ""
						: String.format(
								" | shadow: %d frames, %d sections with %,d quads shade what is in sight, %d of them are left out, nearer in %d pixels",
								shadowFrames, shadowSections / shadowFrames, shadowQuads / shadowFrames, shadowLeft / shadowFrames,
								shadowMissing))
				+ SkyProof.result() + NOTES;
		NOTES.setLength(0);
		noted = 0;
		frames = 0;
		repeated = 0;
		untested = 0;
		badFrames = 0;
		missing = 0;
		extra = 0;
		orderTies = 0;
		orderFrames = 0;
		ties = 0;
		quadsTested = 0;
		flaws = 0;
		flawedFrames = 0;
		shadowFrames = 0;
		shadowSections = 0;
		shadowQuads = 0;
		shadowMissing = 0;
		shadowLeft = 0;
		return text;
	}
}
