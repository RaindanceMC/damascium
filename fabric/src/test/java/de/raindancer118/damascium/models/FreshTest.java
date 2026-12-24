package de.raindancer118.damascium.models;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import net.minecraft.SharedConstants;
import net.minecraft.client.model.geom.LayerDefinitions;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Reads the real pack where somebody put it into run/lab/packs. It is not ours to hand out, so it is not in the repository. */
class FreshTest {
	private static final Path PACK = Path.of("../run/lab/packs/fresh-animations/FreshAnimations.zip");
	private static final List<String> COMPLAINTS = new ArrayList<>();
	private static Map<ModelNames.Model, Family> families;

	@BeforeAll
	static void read() throws Exception {
		assumeTrue(Files.exists(PACK));
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		families = ShapeFiles.read(PackInMemory.of(PACK, "20-3"), Runnable::run, COMPLAINTS::add);
		PackModels.take(families, Runnable::run);
	}

	@Test
	void onlySpidersAskForSomethingTheyDoNotHave() {
		assertEquals(2, COMPLAINTS.size(), COMPLAINTS::toString);
		assertTrue(COMPLAINTS.stream().allMatch(complaint -> complaint.contains("spider.jem completely: body2.")), COMPLAINTS::toString);
	}

	/** The class that is made for a model against going through its expressions one by one. */
	@Test
	void classesDoWhatTheExpressionsSay() {
		var random = new Random(1);
		int[] count = new int[1];
		families.forEach((model, family) -> {
			var layer = LayerDefinitions.createRoots().entrySet().stream().filter(
					entry -> model.equals(ModelNames.of(entry.getKey(), false)) || model.equals(ModelNames.of(entry.getKey(), true)))
					.findFirst().orElseThrow();
			for (var variant : family.variants) {
				var rig = new Rig(layer.getValue().bakeRoot(), new Family(List.of(variant), Map.of(), model, null, ""));
				var memory = PackModels.firstMemory().clone();
				var walk = new Walk(variant);
				for (int frame = 0; frame < 20; frame++) {
					EntityMoment.frame = frame;
					EntityMoment.set(null, random.nextFloat() * 10, random.nextFloat(), frame + random.nextFloat(),
							random.nextFloat() * 90 - 45, random.nextFloat() * 90 - 45, frame > 10 ? random.nextFloat() : 0);
					rig.root.getAllParts().forEach(ModelPart::resetPose);
					var expected = walk.results(rig);
					variant.motion().run(rig.parts(0), rig.written(0), memory, PackModels.shared(),
							new double[EntityOffsets.values().length],
							variant.scratch);
					expected.forEach((place, value) -> {
						if (place.kind() == Place.Kind.PART) {
							var part = rig.parts(0)[variant.bones.indexOf(place.bone())];
							assertEquals((float) (value + place.bone().offset(place.channel())), place.channel().get(part),
									1e-4f + Math.abs(value.floatValue()) * 1e-5f, () -> variant.name + " " + place);
							count[0]++;
						}
					});
				}
			}
		});
		assertTrue(count[0] > 10000, "Only " + count[0]);
	}

	@Test
	void everythingMoves() {
		var wrong = new TreeMap<String, String>();
		int[] count = new int[1];
		LayerDefinitions.createRoots().forEach((layer, definition) -> {
			var model = ModelNames.of(layer, false);
			var family = model == null ? null : families.get(model);
			if (family == null) {
				return;
			}
			var rig = new Rig(definition.bakeRoot(), family);
			var memory = new Memory(new Slots(), BlockPos.ZERO);
			for (int frame = 0; frame < 3; frame++) {
				EntityMoment.frame = frame;
				EntityMoment.age = frame;
				EntityMoment.memory = null;
				rig.move(new double[EntityOffsets.values().length]);
				count[0]++;
			}
			rig.root.getAllParts().forEach(part -> {
				if (!Float
						.isFinite(part.x + part.y + part.z + part.xRot + part.yRot + part.zRot + part.xScale + part.yScale + part.zScale)) {
					wrong.put(layer.toString(), "no number");
				}
			});
		});
		assertEquals(Map.of(), wrong);
		assertTrue(count[0] > 200, "Only " + count[0]);
	}
}
