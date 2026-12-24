package de.raindancer118.damascium.world;

import it.unimi.dsi.fastutil.doubles.DoubleArrayList;
import it.unimi.dsi.fastutil.doubles.DoubleList;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.BitSetDiscreteVoxelShape;
import net.minecraft.world.phys.shapes.DiscreteVoxelShape;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The collision shape of a full block at a position in the world. Computes how far something can move towards it with a few comparisons,
 * without Minecraft's search through all cells of a shape. Lemma "cubes" of docs/proof/world.md. Lithium (LGPL-3.0, CaffeineMC) has such a
 * shape, too.
 */
final class PlacedCube extends VoxelShape {
	private static final double EPSILON = 1.0E-7;
	private static final DiscreteVoxelShape FULL_CELL = fullCell();

	private final double x;
	private final double y;
	private final double z;

	PlacedCube(double x, double y, double z) {
		super(FULL_CELL);
		this.x = x;
		this.y = y;
		this.z = z;
	}

	private static DiscreteVoxelShape fullCell() {
		var cell = new BitSetDiscreteVoxelShape(1, 1, 1);
		cell.fill(0, 0, 0);
		return cell;
	}

	@Override
	public DoubleList getCoords(Direction.Axis axis) {
		double from = axis.choose(x, y, z);
		return DoubleArrayList.wrap(new double[] {from, from + 1.0});
	}

	@Override
	public double collide(Direction.Axis axis, AABB box, double distance) {
		if (Math.abs(distance) < EPSILON) {
			return 0.0;
		}
		return switch (axis) {
			case X -> overlaps(box.minY, box.maxY, y) && overlaps(box.minZ, box.maxZ, z) ? clip(box.minX, box.maxX, x, distance) : distance;
			case Y -> overlaps(box.minZ, box.maxZ, z) && overlaps(box.minX, box.maxX, x) ? clip(box.minY, box.maxY, y, distance) : distance;
			case Z -> overlaps(box.minX, box.maxX, x) && overlaps(box.minY, box.maxY, y) ? clip(box.minZ, box.maxZ, z, distance) : distance;
		};
	}

	/** @return true if the box from {@code min} to {@code max} and the cube from {@code start} on share a piece of this axis */
	private static boolean overlaps(double min, double max, double start) {
		return min + EPSILON < start + 1.0 && max - EPSILON >= start;
	}

	/** @return how much of the distance is left before the box touches the cube that begins at {@code start} */
	private static double clip(double min, double max, double start, double distance) {
		if (distance > 0.0) {
			double gap = start - max;
			return max - EPSILON < start && gap >= -EPSILON ? Math.min(distance, gap) : distance;
		}
		double gap = start + 1.0 - min;
		return min + EPSILON >= start + 1.0 && gap <= EPSILON ? Math.max(distance, gap) : distance;
	}
}
