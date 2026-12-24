package de.raindancer118.damascium.models;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import net.minecraft.SharedConstants;
import net.minecraft.client.model.geom.LayerDefinitions;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** No name in packs may point to a part that this version does not have. */
class ModelNamesTest {
	private static final HashMap<String, ModelPart> ROOTS = new HashMap<>();

	@BeforeAll
	static void bake() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		LayerDefinitions.createRoots().forEach((layer, definition) -> ROOTS.put(ModelNames.key(layer), definition.bakeRoot()));
	}

	private static ModelPart find(ModelPart root, String path) {
		var at = root;
		for (var name : path.isEmpty() ? new String[0] : path.split("/")) {
			if (!at.hasChild(name)) {
				return null;
			}
			at = at.getChild(name);
		}
		return at;
	}

	@Test
	void everyNameLeadsSomewhere() {
		var missing = new TreeSet<String>();
		ModelNames.all().forEach((layer, model) -> {
			var root = ROOTS.get(layer.replace("@block", ""));
			if (root == null) {
				missing.add("the whole of " + layer);
				return;
			}
			model.parts().forEach((name, where) -> {
				var paths = new ArrayList<>(List.of(where.path(), where.content()));
				paths.addAll(where.others());
				paths.stream().filter(path -> find(root, path) == null).forEach(path -> missing.add(layer + ": " + name + " at " + path));
			});
		});
		assertEquals(Set.of(), missing);
	}

	@Test
	void boxesOfMinecraftAllBelongToSomething() {
		var lost = new TreeSet<String>();
		ModelNames.all().forEach((layer, model) -> {
			var family = new Family(List.of(new Variant("any", new Shape(null, -1, List.of()), model, any -> {})), java.util.Map.of(),
					model, null, "");
			ROOTS.get(layer.replace("@block", "")).visit(new com.mojang.blaze3d.vertex.PoseStack(), (pose, path, at, cube) -> {
				// Those are never drawn with this layer, or only as they are
				if (!path.matches("/(cloak|ear|wind_body.*)") && !layer.equals("breeze_wind") && !layer.equals("shulker@block")
						&& family.owner(path.substring(Math.min(1, path.length()))).isEmpty()) {
					lost.add(layer + path);
				}
			});
		});
		assertEquals(Set.of(), lost);
	}

	@Test
	void shulkerBoxesAreNoShulkers() {
		assertTrue(ModelNames.of(net.minecraft.client.model.geom.ModelLayers.SHULKER, true).names().contains("shulker_box"));
		assertTrue(ModelNames.of(net.minecraft.client.model.geom.ModelLayers.SHULKER, false).names().contains("shulker"));
		assertEquals(ModelNames.of(net.minecraft.client.model.geom.ModelLayers.PIG, true),
				ModelNames.of(net.minecraft.client.model.geom.ModelLayers.PIG, false));
	}
}
