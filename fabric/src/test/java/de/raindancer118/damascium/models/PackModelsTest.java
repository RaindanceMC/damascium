package de.raindancer118.damascium.models;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.client.model.geom.LayerDefinitions;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** From the files of a pack to Minecraft's models. */
class PackModelsTest {
	private static final String BOX = "{\"textureSize\": [64, 64], \"models\": [{\"part\": \"body\", \"boxes\": [{\"coordinates\": [0, 0, 0, 1, 1, 1], \"textureOffset\": [0, 0]}]}]}";

	private final List<String> complaints = new ArrayList<>();

	@BeforeAll
	static void start() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	@AfterEach
	void forget() {
		PackModels.take(Map.of(), Runnable::run);
	}

	private Map<ModelNames.Model, Family> read(PackInMemory pack) {
		var found = ShapeFiles.read(pack, Runnable::run, complaints::add);
		PackModels.take(found, Runnable::run);
		return found;
	}

	private static Family of(Map<ModelNames.Model, Family> all, String name) {
		return all.entrySet().stream().filter(entry -> entry.getKey().names().contains(name)).map(Map.Entry::getValue).findFirst()
				.orElse(null);
	}

	private static ModelPart pig() {
		return LayerDefinitions.createRoots().get(ModelLayers.PIG).bakeRoot();
	}

	@Test
	void withoutAPackNothingIsTouched() {
		read(new PackInMemory().with("textures/a.png", ""));
		assertFalse(PackModels.active);
		assertFalse(PackModels.headsMove);
		var pig = pig();
		assertSame(pig, PackModels.bake(ModelLayers.PIG, pig));
	}

	@Test
	void onlyModelsOfThePackAreChanged() {
		read(new PackInMemory().with("optifine/cem/pig.jem", BOX));
		assertTrue(PackModels.active);
		var pig = pig();
		assertNotSame(pig, PackModels.bake(ModelLayers.PIG, pig));
		assertSame(pig, PackModels.bake(ModelLayers.COW, pig));
	}

	@Test
	void aBrokenFileLeavesMinecraftsModel() {
		var found = read(new PackInMemory().with("optifine/cem/pig.jem", "{ nonsense").with("optifine/cem/cow.jem", BOX)
				.with("optifine/cem/bat.jem", new byte[] {-1, 0, 3}).with("optifine/cem/bee.jem", "[".repeat(50000)));
		assertEquals(3, complaints.size(), complaints::toString);
		assertEquals(1, found.size());
		assertTrue(complaints.stream().anyMatch(complaint -> complaint.contains("pig.jem")));
	}

	@Test
	void aBrokenLineIsLeftOut() {
		var found = read(new PackInMemory().with("optifine/cem/pig.jem",
				"{\"textureSize\": [64, 64], \"models\": [{\"part\": \"body\", \"attach\": true, \"animations\": [{\"body.rx\": \"1\", \"body.ry\": \"1 +\", \"body.rz\": \"nobody.rx\", \"rubbish\": \"1\"}]}]}"));
		assertEquals(1, complaints.size());
		assertEquals(1, of(found, "pig").variants.getFirst().program.results.size());
	}

	@Test
	void numberedModelsAreVariants() {
		var found = read(new PackInMemory().with("optifine/cem/pig.jem", BOX).with("optifine/cem/pig2.jem", BOX)
				.with("optifine/cem/pig10.jem", BOX).with("optifine/cem/pig3.jem", "broken"));
		assertEquals(3, of(found, "pig").variants.size());
		assertEquals(1, complaints.size());
	}

	@Test
	void aVariantAloneIsNextToMinecrafts() {
		var pig = of(
				read(new PackInMemory().with("optifine/cem/pig2.jem", BOX).with("optifine/cem/pig.properties",
						"models.1=2\nmaxHeight.1=0")),
				"pig");
		assertEquals(2, pig.variants.size());
		assertTrue(pig.variants.getFirst().shape.pieces().isEmpty());
	}

	@Test
	void foldersOfTheirOwnAreFine() {
		assertEquals(3,
				read(new PackInMemory().with("optifine/cem/pig/pig.jem", BOX).with("emf/cem/cow.jem", BOX).with("emf/cem/bat.jem", BOX)
						.with("optifine/cem/other/bee.jem", BOX)).size());
	}

	@Test
	void namesLeadToFiles() {
		assertEquals("optifine/cem/a.jpm", ShapeFiles.path("a.jpm", "optifine/cem/"));
		assertEquals("optifine/cem/a/b.png", ShapeFiles.path("./a/b.png", "optifine/cem/"));
		assertEquals("optifine/a.png", ShapeFiles.path("~/a.png", "optifine/cem/"));
		assertEquals("textures/a.png", ShapeFiles.path("textures/a.png", "optifine/cem/"));
		assertEquals("mod:textures/a.png", ShapeFiles.path("mod:textures/a.png", "optifine/cem/"));
	}

	@Test
	void onlyRestlessHeadsAreDrawnAnew() {
		var head = "{\"textureSize\": [64, 64], \"models\": [{\"part\": \"head\", \"attach\": true, \"animations\": [{\"head.rx\": \"%s\"}]}]}";
		read(new PackInMemory().with("optifine/cem/head_piglin.jem", head.formatted("head.ry + 1")));
		assertFalse(PackModels.headsMove);
		read(new PackInMemory().with("optifine/cem/head_piglin.jem", head.formatted("sin(time)")));
		assertTrue(PackModels.headsMove);
	}

	/** A variant's boxes are only there for whoever has that variant. */
	@Test
	void onlyOneVariantIsVisible() {
		var pig = of(
				read(new PackInMemory().with("optifine/cem/pig.jem", BOX).with("optifine/cem/pig2.jem", BOX.replace("1, 1, 1", "2, 2, 2"))),
				"pig");
		var rig = new Rig(pig(), pig);
		var body = rig.root.getChild("body");
		assertTrue(body.cubes.isEmpty());
		assertEquals(1, body.children.values().stream().filter(part -> part.visible).count());
	}
}
