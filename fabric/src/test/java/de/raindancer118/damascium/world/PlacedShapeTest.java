package de.raindancer118.damascium.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.junit.jupiter.api.Test;

class PlacedShapeTest {
	private static final Direction.Axis[] AXES = Direction.Axis.values();
	/** Around the distances where Minecraft starts to see two places as one. */
	private static final double[] NUDGES = {0, 0, 0, 1e-9, 5e-8, 1e-7, 1.5e-7, 2e-7, 2.9e-7, 3.1e-7, 1e-6, 1e-3};

	private static List<VoxelShape> shapes() {
		var shapes = new IdentityHashMap<VoxelShape, Boolean>();
		for (var state : Chunks.ALL) {
			if (!state.getBlock().hasDynamicShape()) {
				shapes.put(state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO, CollisionContext.empty()), true);
				shapes.put(state.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO, CollisionContext.empty()), true);
			}
		}
		return shapes.keySet().stream().filter(shape -> !shape.isEmpty()).toList();
	}

	/** Most places of interest are right at an edge of a cell. */
	private static double near(Random random, VoxelShape shape, Direction.Axis axis) {
		if (random.nextInt(4) == 0) {
			return random.nextDouble() * 4 - 1.5;
		}
		var coords = shape.getCoords(axis);
		return coords.getDouble(random.nextInt(coords.size())) + (random.nextBoolean() ? 1 : -1) * NUDGES[random.nextInt(NUDGES.length)];
	}

	private static AABB box(Random random, VoxelShape shape, BlockPos pos) {
		return new AABB(near(random, shape, Direction.Axis.X), near(random, shape, Direction.Axis.Y), near(random, shape, Direction.Axis.Z),
				near(random, shape, Direction.Axis.X), near(random, shape, Direction.Axis.Y), near(random, shape, Direction.Axis.Z))
				.move(pos);
	}

	@Test
	void touchesAndStopsLikeMinecraft() {
		var random = new Random(3);
		var answers = new HashMap<PlacedShape.Contact, Integer>();
		int stopped = 0;
		var shapes = shapes();
		for (var own : shapes) {
			for (int i = 0; i < 400_000 / shapes.size(); i++) {
				var pos = i % 5 == 0 ? BlockPos.ZERO
						: new BlockPos(random.nextInt(2_000_000) - 1_000_000, random.nextInt(384) - 64, random.nextInt(2000) - 1000);
				var expected = own.move(pos.getX(), pos.getY(), pos.getZ());
				var box = box(random, own, pos);
				var boxShape = Shapes.create(box);
				var touch = PlacedShape.contact(own, pos, boxShape);
				answers.merge(touch, 1, Integer::sum);
				if (touch != PlacedShape.Contact.UNCERTAIN) {
					assertEquals(Shapes.joinIsNotEmpty(expected, boxShape, BooleanOp.AND), touch == PlacedShape.Contact.YES,
							() -> own + " at " + pos + " and " + box);
				}
				var placed = PlacedShape.at(own, pos);
				for (var axis : AXES) {
					assertEquals(expected.getCoords(axis), placed.getCoords(axis));
					double way = (random.nextDouble() - 0.5) * Math.pow(10, 1 - random.nextInt(9));
					double wanted = expected.collide(axis, box, way);
					assertEquals(wanted, placed.collide(axis, box, way), () -> axis + " " + way + " " + own + " at " + pos + " and " + box);
					if (wanted != way) {
						stopped++;
					}
				}
			}
		}
		assertTrue(shapes.size() > 100, shapes.size() + " shapes");
		assertTrue(answers.get(PlacedShape.Contact.YES) > 20_000 && answers.get(PlacedShape.Contact.NO) > 20_000, answers.toString());
		assertTrue(stopped > 50_000, stopped + " stops");
	}
}
