package de.raindancer118.damascium.shaders;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.BitSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import org.junit.jupiter.api.Test;

class PackPropertiesTest {
	private final Warnings warnings = new Warnings();

	private PackProperties read(String text) {
		return new PackProperties(text, text, warnings);
	}

	@Test
	void readsHowProgramsAreDrawn() {
		var properties = read("""
				alphaTest.gbuffers_water=GREATER 0.5
				alphaTest.gbuffers_hand=off
				blend.gbuffers_water=SRC_ALPHA ONE_MINUS_SRC_ALPHA ONE ZERO
				blend.gbuffers_water.colortex4=off
				blend.gbuffers_water.gaux1=ONE ONE ONE ONE
				scale.composite=0.5 0.25 0.75
				size.buffer.colortex2=0.5 256
				damascium.enlarged=colortex3 colortex10
				damascium.shift=shiftX shiftY
				damascium.shadowPictures=2
				damascium.smoothNormals=true
				damascium.farPlants=16
				flip.composite1.colortex3=false
				program.world0/composite5.enabled=BLOOM && !FAST
				indirect.composite=2 64
				""");
		assertEquals(new AlphaTest(">", 0.5F), properties.alphaTests.get("gbuffers_water"));
		assertEquals(AlphaTest.OFF, properties.alphaTests.get("gbuffers_hand"));
		assertEquals(new Blend(0x302, 0x303, 1, 0), properties.blends.get("gbuffers_water"));
		assertEquals(Map.of(4, new Blend(1, 1, 1, 1)), properties.bufferBlends.get("gbuffers_water"));
		assertEquals(new PackProperties.Viewport(0.5F, 0.25F, 0.75F), properties.viewports.get("composite"));
		var size = properties.sizes.get(2);
		assertEquals(960, size.width(1920));
		assertEquals(256, size.height(1080));
		assertEquals(BitSet.valueOf(new long[] {1 << 3 | 1 << 10}), properties.enlarged);
		assertEquals(List.of("shiftX", "shiftY"), properties.shift);
		assertEquals(2, properties.shadowPictures);
		assertTrue(properties.hasSmoothNormals);
		assertEquals(16, properties.farPlants);
		assertFalse(read("").hasSmoothNormals);
		assertEquals(Map.of(3, false), properties.flips.get("composite1"));
		assertEquals("BLOOM && !FAST", properties.enabled.get("world0/composite5"));
		assertEquals(new PackProperties.Indirect(2, 64), properties.indirects.get("composite"));
		assertEquals(List.of(), warnings.all());
	}

	@Test
	void readsTextures() {
		var properties = read("""
				texture.noise=/lib/textures/noise.png
				texture.deferred.colortex3=lib/../textures/clouds.png
				texture.gbuffers.gaux4.1=minecraft:textures/atlas/blocks.png
				customTexture.lut=lib/lut.dat TEXTURE_3D RGBA16F 32 16 8 RGBA HALF_FLOAT
				image.voxels=voxelSampler RED_INTEGER R16UI UNSIGNED_SHORT true false 128 64 32
				image.screen=none RGBA RGBA8 BYTE false true 0.5 1.0
				""");
		assertEquals(new TextureSource("/lib/textures/noise.png", null), properties.noise);
		assertEquals("/textures/clouds.png", properties.texture(TextureStage.DEFERRED, "colortex3", "sampler2D").path());
		assertTrue(properties.texture(TextureStage.GBUFFERS, "gaux4", "sampler2D").fromGame());
		assertEquals(32 * 16 * 8 * 8, properties.customTextures.get("lut").raw().bytes());
		var voxels = properties.images.getFirst();
		assertEquals(TextureFormat.R16UI, voxels.format());
		assertEquals(3, voxels.dimensions());
		assertEquals(64, voxels.height());
		assertNull(properties.images.get(1).sampler());
		assertTrue(properties.images.get(1).relative());
		assertEquals(List.of(), warnings.all());
	}

	@Test
	void readsStorageUniformsAndFeatures() {
		var properties = read("""
				iris.features.optional=SSBO CUSTOM_IMAGES
				bufferObject.0=1024
				bufferObject.1=16 true 0.5 1.0
				bufferObject.2=64 ../data.bin
				uniform.float.speed=if(a, 1, 2)
				variable.bool.a=in(biome, 1, 2)
				""");
		assertEquals(List.of("SSBO", "CUSTOM_IMAGES"), properties.optionalFeatures);
		assertEquals(new PackProperties.Storage(1024, false, 0, 0, null), properties.storages.get(0));
		assertEquals(new PackProperties.Storage(16, true, 0.5F, 1, null), properties.storages.get(1));
		assertEquals("/data.bin", properties.storages.get(2).file());
		assertEquals(List.of(new PackProperties.Custom("float", "speed", "if(a, 1, 2)", true),
				new PackProperties.Custom("bool", "a", "in(biome, 1, 2)", false)), properties.customs);
	}

	@Test
	void readsSettingsOfTheGame() {
		var properties = read(
				"clouds=off\nsun=false\nshadow.culling=reversed\nweather=true false\nseparateEntityDraws=true\noldLighting=perhaps\n");
		assertEquals("off", properties.clouds());
		assertFalse(properties.flag("sun", true));
		assertTrue(properties.flag("moon", true));
		assertEquals("reversed", properties.shadowCulling());
		assertTrue(properties.weather());
		assertFalse(properties.weatherParticles());
		assertEquals("mixed", properties.particles());
		assertTrue(properties.flag("oldLighting", true));
		assertEquals(1, warnings.all().size());
	}

	@Test
	void theMenuKeepsTheNamesOfOptions() {
		var properties = new PackProperties("screen=5 1\nscreen.columns=5\n", """
				screen=<profile> SIZE \\
				  [WATER]
				screen.columns=3
				screen.WATER=WAVES
				screen.WATER.columns=1
				sliders=SIZE WAVES
				profile.LOW=SIZE=1 !WAVES
				profile.HIGH=profile.LOW WAVES
				""", warnings);
		assertEquals(List.of("<profile>", "SIZE", "[WATER]"), properties.screens.get(""));
		assertEquals(List.of("WAVES"), properties.screens.get("WATER"));
		assertEquals(Map.of("", 3, "WATER", 1), properties.columns);
		assertEquals(List.of("LOW", "HIGH"), List.copyOf(properties.profiles.keySet()));
		assertEquals(List.of("SIZE", "WAVES"), properties.sliders);
	}

	/** Photon has clouds of three dimensions under the names of color buffers that the same programs read as well. */
	@Test
	void aTextureOnlyTakesThePlaceOfSamplersOfItsKind() {
		var properties = read("""
				texture.composite.colortex0=worley.dat TEXTURE_3D R8 4 4 4 RED UNSIGNED_BYTE
				texture.deferred.colortex6=flat.png
				texture.deferred.colortex6.1=worley.dat TEXTURE_3D R8 4 4 4 RED UNSIGNED_BYTE
				texture.deferred.gaux4=numbers.dat TEXTURE_2D R8UI 4 4 RED_INTEGER UNSIGNED_BYTE
				""");
		assertNull(properties.texture(TextureStage.COMPOSITE, "colortex0", "sampler2D"));
		assertEquals("/worley.dat", properties.texture(TextureStage.COMPOSITE, "colortex0", "sampler3D").path());
		assertEquals("/worley.dat", properties.texture(TextureStage.COMPOSITE, "gcolor", "sampler3D").path());
		assertNull(properties.texture(TextureStage.DEFERRED, "colortex0", "sampler3D"));
		assertEquals("/flat.png", properties.texture(TextureStage.DEFERRED, "colortex6", "sampler2D").path());
		assertEquals("/worley.dat", properties.texture(TextureStage.DEFERRED, "colortex6", "sampler3D").path());
		assertEquals("/numbers.dat", properties.texture(TextureStage.DEFERRED, "colortex7", "usampler2D").path());
		assertEquals(List.of(), warnings.all());
	}

	@Test
	void brokenLinesAreOnlyWarnings() {
		String[] keys = {"scale.a", "size.buffer.colortex1", "size.buffer.colortex99", "alphaTest.a", "blend.a", "blend.a.colortex1",
			"indirect.a", "program.a.enabled", "program", "bufferObject.1", "bufferObject.x", "texture.noise", "texture.deferred.a",
			"texture.nowhere.a", "texture.a", "customTexture.a", "image.a", "flip.a.colortex1", "flip.a", "uniform.float.a", "uniform.a",
			"variable.a.b.c", ".", "..", "a."};
		String[] words = {"0.5", "1", "-1", "ONE", "ZERO", "GREATER", "off", "true", "RGBA8", "RGBA", "UNSIGNED_BYTE", "TEXTURE_2D", "none",
			"a/b.png", "minecraft:a", "99999999999", "NaN", "("};
		var random = new Random(1);
		for (int round = 0; round < 5000; round++) {
			var text = new StringBuilder(keys[random.nextInt(keys.length)]).append('=');
			for (int i = random.nextInt(10); i > 0; i--) {
				text.append(words[random.nextInt(words.length)]).append(' ');
			}
			new PackProperties(text.toString(), text.toString(), new Warnings());
		}
	}
}
