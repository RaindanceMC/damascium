package de.raindancer118.damascium.models;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.util.RandomSource;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Boxes of a pack are compared with those that Minecraft makes itself. */
class GeometryTest {
	private static Shape shape(String text) {
		return Shape.read(text.replace('\'', '"'), file -> null);
	}

	private static ModelPart.Cube cube(String piece) {
		var first = shape("{'textureSize': [64, 32], 'models': [" + piece + "]}").pieces().getFirst();
		return Boxes.cube(first.boxes.getFirst(), first, 0, 0, 0);
	}

	private static ModelPart.Cube minecrafts(CubeListBuilder builder) {
		var mesh = new MeshDefinition();
		mesh.getRoot().addOrReplaceChild("a", builder, PartPose.ZERO);
		return LayerDefinition.create(mesh, 64, 32).bakeRoot().getChild("a").getRandomCube(RandomSource.create(0));
	}

	/** Corners with their texture, by the side they are on. */
	private static Set<String> look(ModelPart.Cube cube) {
		var all = new TreeSet<String>();
		for (var side : cube.polygons) {
			for (var corner : side.vertices) {
				all.add("%s %s %.4f %.4f".formatted(side.normal, corner.pos, corner.u, corner.v));
			}
		}
		return all;
	}

	@Test
	void boxesAreMinecrafts() {
		assertEquals(look(minecrafts(CubeListBuilder.create().texOffs(3, 5).addBox(-4, -8, -3, 8, 6, 4, new CubeDeformation(0.5f)))),
				look(cube("{'boxes': [{'coordinates': [-4, -8, -3, 8, 6, 4], 'textureOffset': [3, 5], 'sizeAdd': 0.5}]}")));
	}

	/** The usual way to write it: y points up and x to the other side. */
	@Test
	void turnedAxesGiveTheSameBox() {
		assertEquals(look(minecrafts(CubeListBuilder.create().texOffs(3, 5).addBox(-1, -8, -3, 8, 6, 4))),
				look(cube("{'invertAxis': 'xy', 'boxes': [{'coordinates': [-7, 2, -3, 8, 6, 4], 'textureOffset': [3, 5]}]}")));
	}

	@Test
	void mirroredBoxesAreMinecrafts() {
		assertEquals(look(minecrafts(CubeListBuilder.create().texOffs(3, 5).mirror().addBox(-4, -8, -3, 8, 6, 4))),
				look(cube("{'mirrorTexture': 'u', 'boxes': [{'coordinates': [-4, -8, -3, 8, 6, 4], 'textureOffset': [3, 5]}]}")));
	}

	/** Side by side as the documentation draws the usual box: the pack's up is where y grows, and there it counts from the other corner. */
	@Test
	void sidesOfTheirOwnGiveTheSameBox() {
		int u = 3;
		int v = 5;
		int w = 8;
		int h = 6;
		int d = 4;
		var sides = "'uvEast': [%d, %d, %d, %d], 'uvNorth': [%d, %d, %d, %d], 'uvWest': [%d, %d, %d, %d], 'uvSouth': [%d, %d, %d, %d], 'uvUp': [%d, %d, %d, %d], 'uvDown': [%d, %d, %d, %d]"
				.formatted(u, v + d, u + d, v + d + h, u + d, v + d, u + d + w, v + d + h, u + d + w, v + d, u + d + w + d, v + d + h,
						u + d + w + d, v + d, u + d + w + d + w, v + d + h, u + d + w, v + d, u + d, v, u + d + w + w, v, u + d + w, v + d);
		assertEquals(look(cube("{'invertAxis': 'xy', 'boxes': [{'coordinates': [-4, 2, -3, 8, 6, 4], 'textureOffset': [3, 5]}]}")),
				look(cube("{'invertAxis': 'xy', 'boxes': [{'coordinates': [-4, 2, -3, 8, 6, 4], " + sides + "}]}")));
	}

	@Test
	void sidesCanBeMissing() {
		var cube = cube("{'boxes': [{'coordinates': [0, 0, 0, 1, 1, 1], 'uvNorth': [0, 0, 1, 1]}]}");
		assertEquals(1, cube.polygons.length);
		assertEquals(new Vector3f(0, 0, -1), cube.polygons[0].normal);
	}

	@Test
	void eachAxisGrowsOnItsOwn() {
		assertEquals(look(minecrafts(CubeListBuilder.create().addBox(0, 0, 0, 2, 2, 2, new CubeDeformation(1, 2, 3)))),
				look(cube("{'boxes': [{'coordinates': [0, 0, 0, 2, 2, 2], 'textureOffset': [0, 0], 'sizesAdd': [1, 2, 3]}]}")));
	}

	private static List<Vector3f> corners(ModelPart root) {
		var all = new ArrayList<Vector3f>();
		root.visit(new PoseStack(), (pose, path, at, cube) -> {
			for (var side : cube.polygons) {
				for (var corner : side.vertices) {
					all.add(pose.pose().transformPosition(new Vector3f(corner.pos).div(16)).mul(16).round());
				}
			}
		});
		return all;
	}

	@Test
	void replacedPartsKeepTheirPlace() {
		var toy = new Toy(
				"{'textureSize': [64, 64], 'models': [{'part': 'body', 'invertAxis': 'xy', 'translate': [0, -10, 0], 'boxes': [{'coordinates': [0, 1, 0, 1, 1, 1], 'textureOffset': [0, 0]}]}]}"
						.replace('\'', '"'));
		var body = toy.rig.root.getChild("body");
		assertEquals(PartPose.offset(0, 5, 0).y, body.y);
		assertEquals(1, body.cubes.size());
		// 5 of Minecraft, 10 of the pack, and the box from -2 to -1
		assertEquals(13, body.cubes.getFirst().polygons[0].vertices[0].pos.y() + 5, 1.01);
		assertEquals(1, toy.rig.root.getChild("head").cubes.size());
	}

	@Test
	void replacedPartsTakeNamelessChildrenAlong() {
		var toy = new Toy("{\"textureSize\": [64, 64], \"models\": [{\"part\": \"head\", \"boxes\": []}]}");
		assertTrue(toy.head().cubes.isEmpty());
		assertTrue(toy.head().getChild("ear").cubes.isEmpty(), "Nobody can name it, so it belongs to the head");
		assertEquals(1, toy.head().getChild("hat").cubes.size(), "It has a name of its own");
	}

	@Test
	void attachedPiecesAreExtra() {
		var toy = new Toy(
				"{\"textureSize\": [64, 64], \"models\": [{\"part\": \"head\", \"attach\": \"true\", \"boxes\": [{\"coordinates\": [0, 0, 0, 1, 1, 1], \"textureOffset\": [0, 0]}]}]}");
		assertEquals(2, toy.head().cubes.size());
		assertEquals(1, toy.head().getChild("ear").cubes.size());
	}

	/** The one piece is written right into Minecraft's part, the other one has to be a part, because something may move it. */
	@Test
	void piecesAreAtTheSamePlaceWithOrWithoutAnimation() {
		var pieces = "{'textureSize': [64, 64], 'models': [{'part': 'body', 'id': 'b', 'invertAxis': 'xy', 'translate': [1, 2, 3], 'submodels': [{'id': 'c', 'invertAxis': 'xy', 'translate': [4, 5, 6], 'boxes': [{'coordinates': [0, 0, 0, 2, 3, 4], 'textureOffset': [0, 0]}], "
				+ "'submodels': [{'id': 'd', 'invertAxis': 'xy', 'rotate': [0, 90, 0], 'boxes': [{'coordinates': [0, 0, 0, 2, 3, 4], 'textureOffset': [0, 0]}]}]}]}";
		var still = new Toy((pieces + "]}").replace('\'', '"'));
		var moving = new Toy((pieces + ", {'part': 'head', 'attach': true, 'animations': [{'c.tx': 'c.tx', 'c.rx': '0', 'd.ty': '0'}]}]}")
				.replace('\'', '"'));
		moving.move(moving.remembers());
		var expected = new TreeSet<>(corners(still.rig.root).stream().map(Object::toString).toList());
		assertEquals(expected, new TreeSet<>(corners(moving.rig.root).stream().map(Object::toString).toList()));
		assertEquals(List.of(), moving.complaints);
	}

	@Test
	void oneModelTakesOverFromAnother() {
		var shape = Shape.read(
				"{\"textureSize\": [64, 32], \"models\": [{\"part\": \"head\", \"id\": \"a\", \"mirrorTexture\": \"u\", \"model\": \"a.jpm\"}, {\"part\": \"body\", \"baseId\": \"a\"}]}",
				file -> file.equals("a.jpm")
						? "{\"part\": \"nothing\", \"textureSize\": [16, 16], \"boxes\": [{\"coordinates\": [0, 0, 0, 1, 1, 1], \"textureOffset\": [0, 0]}]}"
						: null);
		assertEquals("body", shape.pieces().get(1).part);
		assertTrue(shape.pieces().get(1).mirrorsU);
		assertEquals(1, shape.pieces().get(1).boxes.size());
		assertEquals(16, shape.pieces().getFirst().width);
	}

	@Test
	void whatIsNotWrittenIsMinecrafts() {
		var shape = shape("{'textureSize': [64, 32], 'models': []}");
		assertNull(shape.texture());
		assertEquals(-1, shape.shadow());
		assertEquals(0.5f, shape("{'textureSize': [64, 32], 'shadowSize': 0.5, 'texture': 'a.png', 'models': []}").shadow());
	}

	@ParameterizedTest
	@ValueSource(
			strings = {"", "[]", "{", "{'models': 3}", "{'models': [3]}", "{'models': [{'boxes': [{}]}]}",
				"{'models': [{'boxes': [{'coordinates': [1, 2]}]}]}", "{'models': [{'translate': ['a', 0, 0]}]}",
				"{'models': [{'model': 'missing.jpm'}]}", "{'models': [{'baseId': 'missing'}]}", "{'textureSize': [0, 0], 'models': [{}]}",
				"{'models': [{'boxes': [{'coordinates': [1e999, 0, 0, 1, 1, 1]}]}]}"})
	void nonsenseIsNamed(String text) {
		assertThrows(Broken.class, () -> shape(text));
	}

	@Test
	void turnsAreInTheOrderOfMinecraft() {
		var piece = shape("{'textureSize': [64, 32], 'models': [{'invertAxis': 'xy', 'rotate': [90, 180, 45]}]}").pieces().getFirst();
		assertArrayEquals(new float[] {(float) -Math.PI / 2, (float) -Math.PI, (float) Math.PI / 4}, piece.rotate, 1e-6f);
	}
}
