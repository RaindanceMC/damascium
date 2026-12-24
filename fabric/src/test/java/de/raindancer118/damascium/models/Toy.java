package de.raindancer118.damascium.models;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.core.BlockPos;

/** One small model of Minecraft with a head that has a hat, a body, and what a pack makes of it. */
final class Toy {
	static final ModelNames.Model MODEL = new ModelNames.Model(List.of("toy"),
			Map.of("root", new ModelNames.Where("", "", List.of()), "head", new ModelNames.Where("head", "head", List.of()), "hat",
					new ModelNames.Where("head/hat", "head/hat", List.of()), "body", new ModelNames.Where("body", "body", List.of())));

	final List<String> complaints = new ArrayList<>();
	final Rig rig;
	final Slots memory = new Slots();
	final double[] shared;
	final Family family;
	final double[] around = new double[EntityOffsets.values().length];

	Toy(String jem) {
		var variant = new Variant("toy", Shape.read(jem, file -> null), MODEL, complaints::add);
		family = new Family(List.of(variant), Map.of(), MODEL, null, "optifine/cem/");
		PackModels.take(Map.of(MODEL, family), Runnable::run);
		variant.register(memory, new Slots());
		shared = PackModels.shared();
		rig = new Rig(minecrafts(), family);
	}

	/** @param animations like "head.rx": "1" */
	static Toy moving(String animations) {
		var toy = new Toy(
				"{'textureSize': [64, 64], 'models': [{'part': 'head', 'id': 'h', 'attach': true, 'submodels': [{'id': 'nose', 'translate': [1, 2, 3], 'boxes': [{'coordinates': [0, 0, 0, 1, 1, 1], 'textureOffset': [0, 0]}]}], 'animations': [{"
						.replace('\'', '"') + animations + "}]}]}");
		assertEquals(List.of(), toy.complaints);
		return toy;
	}

	static ModelPart minecrafts() {
		var mesh = new MeshDefinition();
		var head = mesh.getRoot().addOrReplaceChild("head", CubeListBuilder.create().texOffs(0, 0).addBox(-4, -8, -4, 8, 8, 8),
				PartPose.offset(0, 4, 0));
		head.addOrReplaceChild("hat", CubeListBuilder.create().texOffs(32, 0).addBox(-4, -8, -4, 8, 8, 8), PartPose.ZERO);
		head.addOrReplaceChild("ear", CubeListBuilder.create().texOffs(32, 0).addBox(0, 0, 0, 1, 1, 1), PartPose.offset(3, 0, 0));
		mesh.getRoot().addOrReplaceChild("body", CubeListBuilder.create().texOffs(16, 16).addBox(-4, 0, -2, 8, 12, 4),
				PartPose.offset(0, 5, 0));
		return LayerDefinition.create(mesh, 64, 64).bakeRoot();
	}

	Memory remembers() {
		return new Memory(slots(), BlockPos.ZERO);
	}

	private Slots slots() {
		var slots = new Slots();
		for (int i = 0; i < PackModels.firstMemory().length; i++) {
			slots.add(Integer.toString(i), PackModels.firstMemory()[i]);
		}
		return slots;
	}

	/** Moves it like the game: Minecraft first, which does not know about sizes here. */
	Toy move(Memory memory) {
		EntityMoment.memory = memory;
		rig.move(around);
		EntityMoment.memory = null;
		return this;
	}

	ModelPart head() {
		return rig.root.getChild("head");
	}

	static float eval(String expression) {
		return moving("\"head.sx\": \"" + expression + "\"").move(null).head().xScale;
	}
}
