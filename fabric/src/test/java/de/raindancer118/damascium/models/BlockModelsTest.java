package de.raindancer118.damascium.models;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** What is different about blocks and untouched parts in this version of Minecraft. Later ones put every part back before they move it. */
class BlockModelsTest {
	@BeforeAll
	static void start() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	@AfterEach
	void forget() {
		PackModels.take(Map.of(), Runnable::run);
	}

	private static void take(PackInMemory pack) {
		PackModels.take(ShapeFiles.read(pack, Runnable::run, any -> {}), Runnable::run);
	}

	@Test
	void onlyRestlessHeadsAreDrawnAnew() {
		var head = "{\"textureSize\": [64, 64], \"models\": [{\"part\": \"head\", \"attach\": true, \"animations\": [{\"head.rx\": \"%s\"}]}]}";
		take(new PackInMemory().with("optifine/cem/head_piglin.jem", head.formatted("head.ry + 1")));
		assertFalse(PackModels.headsMove);
		take(new PackInMemory().with("optifine/cem/head_piglin.jem", head.formatted("sin(time)")));
		assertTrue(PackModels.headsMove);
	}

	@Test
	void shulkerBoxesAreNoShulkers() {
		assertTrue(ModelNames.of(ModelLayers.SHULKER, true).names().contains("shulker_box"));
		assertTrue(ModelNames.of(ModelLayers.SHULKER, false).names().contains("shulker"));
		assertEquals(ModelNames.of(ModelLayers.PIG, true),
				ModelNames.of(ModelLayers.PIG, false));
	}

	/** Minecraft sets some angles in every frame, others never. Those belong to the pack. */
	@Test
	void partsGoOnWhereTheEntityLeftThem() {
		var toy = Toy.moving("\"head.rx\": \"head.rx + 1\"");
		var one = toy.remembers();
		var other = toy.remembers();
		toy.move(one).move(one).move(other);
		assertEquals(1, toy.head().xRot, "Minecraft did not touch it, but it was another one's");
		assertEquals(3, toy.move(one).head().xRot);
		toy.head().xRot = 0.25f;
		assertEquals(1.25f, toy.move(one).head().xRot);
	}
}
