package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import com.mojang.renderpearl.api.pipeline.ShaderType;
import java.util.Random;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

/** Lemmas 42 and 43 of docs/PROOF.md. */
class ShaderEditsTest {
	private static final Identifier OURS = Identifier.fromNamespaceAndPath("damascium", "core/terrain");
	private static final Identifier TERRAIN = Identifier.withDefaultNamespace("core/terrain");
	private static final Identifier SKY_OCCLUDER = Identifier.withDefaultNamespace("core/sky_occluder");

	/** @param haze where it starts and ends, and where the end of the view starts and ends */
	private record Fog(float start, float end, float viewStart, float viewEnd) {
		static float linear(float distance, float start, float end) {
			return distance <= start ? 0 : distance >= end ? 1 : (distance - start) / (end - start);
		}

		/** Like terrain.vsh. */
		boolean clear(float spherical, float cylindrical) {
			return start < end && spherical <= start * (1 - 0.9F) + end * 0.9F - 1 && cylindrical <= viewStart - 1;
		}
	}

	@Test
	void whatIsInClearAirHasOnlyHaze() {
		var random = new Random(42);
		int clear = 0;
		for (int i = 0; i < 3_000_000; i++) {
			float start = random.nextInt(4) == 0 ? -8 : random.nextFloat() * 200;
			float viewEnd = 32 + random.nextInt(4064);
			var fog = new Fog(start, start + random.nextFloat() * (random.nextBoolean() ? 100 : 2000),
					viewEnd - Math.clamp(viewEnd / 10, 4, 64), viewEnd);
			float x = (random.nextFloat() - 0.5F) * 2 * viewEnd, y = (random.nextFloat() - 0.5F) * 400,
					z = (random.nextFloat() - 0.5F) * 2 * viewEnd;
			float spherical = 0, cylindrical = 0, alpha = 0;
			float a = random.nextFloat(), b = random.nextInt(3) == 0 ? random.nextFloat() * 0.04F : random.nextFloat() * (1 - a);
			float[] shares = {Math.max(0, 1 - a - b), a, b};
			float sum = shares[0] + shares[1] + shares[2];
			for (float share : shares) {
				double cx = x + random.nextFloat() * 13, cy = y + random.nextFloat() * 13, cz = z + random.nextFloat() * 13;
				float s = (float) Math.sqrt(cx * cx + cy * cy + cz * cz), c = (float) Math.max(Math.sqrt(cx * cx + cz * cz), Math.abs(cy));
				spherical += share / sum * s;
				cylindrical += share / sum * c;
				alpha += share / sum * (fog.clear(s, c) ? 2 : 1);
			}
			if (alpha <= 1.97F) {
				continue;
			}
			clear++;
			float haze = Fog.linear(spherical, fog.start, fog.end);
			assertEquals(0, Fog.linear(cylindrical, fog.viewStart, fog.viewEnd));
			assertTrue(haze < 0.9F, () -> "haze " + haze);
			assertEquals(haze, Math.max((spherical - fog.start) / (fog.end - fog.start), 0));
		}
		assertTrue(clear > 300_000, "only " + clear + " pixels in clear air");
	}

	@Test
	void minecraftsPixelsAreChanged() {
		assumeTrue(ShaderEdits.inGame("core/sky_occluder", ShaderType.VERTEX) != null, "older fog");
		var pixels = ShaderEdits.edit(null, OURS, ShaderType.FRAGMENT, ShaderEditsTest::minecrafts);
		assertNotEquals(minecrafts(TERRAIN, ShaderType.FRAGMENT), pixels);
		assertFalse(pixels.contains(" * vertexColor;"));
		assertTrue(corners(ShaderEditsTest::minecrafts).contains("#define CLEAR_AIR"));
	}

	/** Up to 26.3, where the shader never reads what is behind. */
	@Test
	void olderFogStaysAsItIs() {
		assumeTrue(ShaderEdits.inGame("core/sky_occluder", ShaderType.VERTEX) == null, "newer fog");
		assertEquals(minecrafts(TERRAIN, ShaderType.FRAGMENT),
				withoutAir(ShaderEdits.edit(null, OURS, ShaderType.FRAGMENT, ShaderEditsTest::minecrafts)));
		assertFalse(corners(ShaderEditsTest::minecrafts).contains("#define CLEAR_AIR"));
	}

	@Test
	void theAirIsOnlyThereIfItIsSwitchedOn() {
		var pixels = minecrafts(TERRAIN, ShaderType.FRAGMENT);
		assertTrue(AirEdit.fits(pixels));
		var changed = AirEdit.of(pixels);
		assertEquals(pixels, withoutAir(changed));
		assertTrue(changed.indexOf("uniform Atmosphere") < changed.indexOf("void main()"));
		assertTrue(changed.indexOf("vec4 color = ") < changed.indexOf("color.rgb = underSky("));
		assertTrue(changed.indexOf("color.rgb = throughAir(") < changed.lastIndexOf("fragColor"));
		assertFalse(changed.contains("#include \"") || changed.contains("#include <damascium:"));
	}

	/** What the compiler sees without AIR. The rest of the switches stay in the text. */
	private static String withoutAir(String pixels) {
		var text = new StringBuilder();
		int depth = 0;
		for (var line : pixels.split("(?<=\n)")) {
			var plain = line.strip();
			if (depth > 0) {
				depth += plain.startsWith("#if") ? 1 : plain.startsWith("#endif") ? -1 : 0;
			} else if (plain.equals("#ifdef AIR")) {
				depth = 1;
			} else {
				text.append(line);
			}
		}
		return text.toString();
	}

	@Test
	void packsKeepTheirPixels() {
		var packs = minecrafts(TERRAIN, ShaderType.FRAGMENT) + "// mine";
		assertSame(packs, ShaderEdits.edit(null, OURS, ShaderType.FRAGMENT, (id, type) -> packs));
		assertFalse(corners((id, type) -> packs).contains("#define CLEAR_AIR"));
	}

	@Test
	void theSkyIsOnlyHiddenBelowTheHorizon() {
		var corners = ShaderEdits.inGame("core/sky_occluder", ShaderType.VERTEX);
		assumeTrue(corners != null, "older sky");
		var changed = ShaderEdits.edit(corners, SKY_OCCLUDER, ShaderType.VERTEX, ShaderEditsTest::minecrafts);
		assertTrue(changed.indexOf("viewDirection = unproject(") < changed.indexOf("dot(ModelViewMat[1].xyz, viewDirection)"));
		assertTrue(changed.indexOf("SkyOccluderInfo") < changed.indexOf("void main()"));
		assertEquals(changed.chars().filter(c -> c == '{').count(), changed.chars().filter(c -> c == '}').count());
		var packs = corners + "// mine";
		assertSame(packs, ShaderEdits.edit(packs, SKY_OCCLUDER, ShaderType.VERTEX, ShaderEditsTest::minecrafts));
	}

	@Test
	void whateverElseThereIsStaysTheSame() {
		var other = Identifier.withDefaultNamespace("core/sky");
		assertSame("text", ShaderEdits.edit("text", other, ShaderType.VERTEX, ShaderEditsTest::minecrafts));
		assertNull(ShaderEdits.edit(null, other, ShaderType.VERTEX, ShaderEditsTest::minecrafts));
	}

	private static String corners(ShaderEdits.Source all) {
		return ShaderEdits.edit(null, OURS, ShaderType.VERTEX, all);
	}

	private static String minecrafts(Identifier id, ShaderType type) {
		return ShaderEdits.inGame(id.getPath(), type);
	}
}
