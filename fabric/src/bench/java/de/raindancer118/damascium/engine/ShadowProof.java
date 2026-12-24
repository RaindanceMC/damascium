package de.raindancer118.damascium.engine;

import de.raindancer118.damascium.duel.Notes;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * Also builds what nobody can see, and counts the pixels of the shadow map in which any of it would be nearer to the light:
 * {@code -Dduel.proof=shadow}.
 */
public final class ShadowProof {
	public static final boolean IS_WANTED = "shadow".equals(System.getProperty("duel.proof"));
	/** How far a section reaches beyond its middle, with some room for what sticks out. */
	private static final int HALF = 8;

	/** Slots of sections from which every line of light goes through or close by something in sight. */
	private static final Set<Integer> SHADING = new HashSet<>();
	private static final Notes NOTES = new Notes();
	private static int frames;
	private static long sections;
	private static long quadsDrawn;
	private static long nearer;
	private static long leftOut;

	private ShadowProof() {}

	/**
	 * Lemma 38: whatever is left out is behind something else for the light, so drawing it would not change a single pixel. That also goes
	 * for the sides of those that are on the map, if the light does not fall on them.
	 *
	 * @param renderer its type is not public, and neither is that of the light
	 */
	public static void check(Object renderer, int layer, Object from) {
		var gpu = (ComputeRenderer) renderer;
		var light = (Viewpoint) from;
		var passes = gpu.pack.passes;
		if (layer == Layer.TRIPWIRE || passes.everyShadow()) {
			return;
		}
		var casters = layer == Layer.TRANSLUCENT ? gpu.shadows.translucent : gpu.shadows.opaque;
		var thrown = Arrays.stream(casters.entries).map(ShadowCasters::id).boxed().collect(Collectors.toSet());
		ProofQuads.forgetOthersThan(gpu);
		// Sections still come in while the search stays the same
		if (layer == Layer.SOLID) {
			findShading(Engine.current().reach, passes.lightDirection());
		}
		float reach = passes.shadowReach() < 0 ? 1E9F : passes.shadowReach();
		int[] all = ProofQuads.sections().stream()
				.filter(section -> section.total > 0 && SHADING.contains(section.slot) && isClose(section, reach, light.camera()))
				.mapToInt(section -> section.slot).toArray();
		if (layer == Layer.SOLID) {
			frames++;
			sections += all.length;
			leftOut += Arrays.stream(all).filter(slot -> !thrown.contains(ProofQuads.section(slot).id)).count();
		}
		int[] quads = ProofQuads.of(all, layer);
		quadsDrawn += quads.length;
		int holes = countNearer(gpu, layer, quads, light);
		nearer += holes;
		if (holes > 0 && NOTES.hasRoom()) {
			var culprits = Arrays.stream(all).filter(slot -> countNearer(gpu, layer, ProofQuads.of(new int[] {slot}, layer), light) > 0)
					.limit(4).mapToObj(ProofQuads::section)
					.map(section -> String.format(" %d/%d/%d %s", section.x, section.y, section.z,
							thrown.contains(section.id) ? "drawn" : "left out"))
					.collect(Collectors.joining());
			NOTES.add("%n   shadow of frame %d: %d nearer in layer %d, from%s, camera %s, light %s", frames, holes, layer, culprits,
					light.camera(), passes.lightDirection());
		}
	}

	private static int countNearer(ComputeRenderer gpu, int layer, int[] quads, Viewpoint light) {
		int count = quads.length == 0 ? 0 : ProofQuads.countNearer(gpu, layer, quads, false, light);
		TerrainRenderer.release();
		return count;
	}

	private static void findShading(Reachable reach, Vector3f light) {
		SHADING.clear();
		var seen = ProofQuads.sections().stream().filter(section -> reach.isVisible(section.slot)).toList();
		for (var section : ProofQuads.sections()) {
			if (section.total > 0 && seen.stream().anyMatch(other -> isAbove(section, other, light))) {
				SHADING.add(section.slot);
			}
		}
		if (SHADING.isEmpty() && NOTES.hasRoom()) {
			NOTES.add("%n   nothing to check in frame %d: %d sections, %d of them in sight, light %s", frames, ProofQuads.sections().size(),
					seen.size(), light);
		}
	}

	private static boolean isAbove(Section section, Section seen, Vector3f light) {
		float least = 0;
		float most = Float.MAX_VALUE;
		for (int axis = 0; axis < 3; axis++) {
			int away = 16 * (axis == 0 ? section.x - seen.x : axis == 1 ? section.y - seen.y : section.z - seen.z);
			float speed = light.get(axis);
			if (speed == 0) {
				if (Math.abs(away) > HALF) {
					return false;
				}
				continue;
			}
			least = Math.max(least, Math.min((away - HALF) / speed, (away + HALF) / speed));
			most = Math.min(most, Math.max((away - HALF) / speed, (away + HALF) / speed));
		}
		return least <= most;
	}

	private static boolean isClose(Section section, float reach, Vec3 camera) {
		double x = section.x * 16 - camera.x;
		double y = section.y * 16 - camera.y;
		double z = section.z * 16 - camera.z;
		return Math.max(x, Math.max(y, z)) - 1.125 < reach && Math.min(x, Math.min(y, z)) + 17.125 > -reach;
	}

	/** For the report, then starts over. */
	static String result() {
		var text = frames == 0 ? ""
				: String.format(" | shadow: %d frames, %d sections with %,d quads shade what is in sight, %d of them are left out, "
						+ "nearer in %d pixels", frames, sections / frames, quadsDrawn / frames, leftOut / frames, nearer);
		frames = 0;
		sections = 0;
		quadsDrawn = 0;
		nearer = 0;
		leftOut = 0;
		return text + NOTES.take();
	}
}
