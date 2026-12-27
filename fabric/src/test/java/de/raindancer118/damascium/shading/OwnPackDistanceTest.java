package de.raindancer118.damascium.shading;

import de.raindancer118.damascium.engine.FarTerrain;
import de.raindancer118.damascium.shaders.AlphaTest;
import de.raindancer118.damascium.shaders.DistantInputs;
import de.raindancer118.damascium.shaders.Glslang;
import de.raindancer118.damascium.shaders.OwnPackTest;
import de.raindancer118.damascium.shaders.ProgramId;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class OwnPackDistanceTest {
	@TempDir
	Path folder;

	@Test
	void itsFarTerrainIsColoredPixelByPixel() throws Exception {
		Assumptions.assumeTrue(Files.isExecutable(Glslang.PATH));
		for (var saved : OwnPackTest.profiles()) {
			try (var pack = OwnPackTest.open(saved, true)) {
				for (var dimension : List.of("minecraft:overworld", "minecraft:the_nether", "minecraft:the_end")) {
					var program = pack.dimension(dimension).program(ProgramId.DH_TERRAIN);
					var ground = DistantInputs.opaqueTerrain(DistantTerrainTest.corners(true));
					DistantTerrainTest.checkDepth(folder, program.translate(ground, AlphaTest.OFF));
					var plants = DistantInputs.plants(Sources.lines(FarTerrain.inputs(true, true)), pack.properties().farPlants);
					DistantTerrainTest.checkDepth(folder, program.translate(plants, AlphaTest.OFF));
				}
			}
		}
	}
}
