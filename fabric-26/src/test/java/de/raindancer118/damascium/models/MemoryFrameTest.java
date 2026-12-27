package de.raindancer118.damascium.models;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import net.minecraft.SharedConstants;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Minecraft moves a model for every layer on it. The pack still has to see each frame once. */
class MemoryFrameTest {
	@BeforeAll
	static void start() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	@Test
	void eachRigKeepsTheBeginningOfTheFrame() {
		var toy = Toy.moving("\"var.a\": \"var.a + 1\", \"head.sx\": \"var.a\"");
		var other = new Rig(Toy.minecrafts(), toy.family);
		var memory = toy.remembers();
		int slot = toy.rig.slots()[0];
		assertNull(memory.beginning(toy.rig, 1));
		toy.move(memory);
		assertEquals(1, memory.values[slot]);
		assertArrayEquals(new double[] {0}, memory.beginning(toy.rig, 1));
		assertNull(memory.beginning(other, 1), "Another model has not been there yet");
		assertNull(memory.beginning(toy.rig, 2));
		assertArrayEquals(new double[] {1}, memory.beginning(toy.rig, 2));
	}

	@Test
	void whatMinecraftPutBackIsMinecrafts() {
		var toy = Toy.moving("\"head.rx\": \"head.rx + 1\"");
		var memory = toy.remembers();
		assertEquals(1, toy.move(memory).move(memory).head().xRot);
	}

	@Test
	void sizesInTheFileAreThereAfterEveryReset() {
		var toy = new Toy(
				"{\"textureSize\": [64, 64], \"models\": [{\"part\": \"head\", \"id\": \"h\", \"scale\": 2, \"boxes\": [{\"coordinates\": [0, 0, 0, 1, 1, 1], \"textureOffset\": [0, 0]}], \"animations\": [{\"h.rx\": \"1\"}]}]}");
		toy.rig.root.getAllParts().forEach(ModelPart::resetPose);
		assertEquals(1, toy.rig.root.getAllParts().stream().filter(part -> part.xScale == 2).count());
	}
}
