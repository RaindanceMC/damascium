package de.raindancer118.damascium.world;

import it.unimi.dsi.fastutil.doubles.DoubleArrayList;
import it.unimi.dsi.fastutil.doubles.DoubleList;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.BitSetDiscreteVoxelShape;
import net.minecraft.world.phys.shapes.DiscreteVoxelShape;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A full block somewhere in the world. Knows how far something can move towards it without Minecraft's search through all cells of
 * a shape. See docs/proof/world.md, lemma "cubes". Lithium (LGPL-3.0, CaffeineMC) has such a shape, too.
 */
final class PlacedCube extends VoxelShape {
	private static final double EPSILON = 1.0E-7;
	private static final DiscreteVoxelShape CELL = cell();

	private final double x;
	private final double y;
	private final double z;

	PlacedCube(double x, double y, double z) {
		super(CELL);
		this.x = x;
		this.y = y;
		this.z = z;
	}

	private static DiscreteVoxelShape cell() {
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
	public double collide(Direction.Axis axis, AABB box, double way) {
		if (Math.abs(way) < EPSILON) {
			return 0.0;
		}
		return switch (axis) {
			case X -> touches(box.minY, box.maxY, y) && touches(box.minZ, box.maxZ, z) ? stop(box.minX, box.maxX, x, way) : way;
			case Y -> touches(box.minZ, box.maxZ, z) && touches(box.minX, box.maxX, x) ? stop(box.minY, box.maxY, y, way) : way;
			case Z -> touches(box.minX, box.maxX, x) && touches(box.minY, box.maxY, y) ? stop(box.minZ, box.maxZ, z, way) : way;
		};
	}

	private static boolean touches(double min, double max, double from) {
		return min + EPSILON < from + 1.0 && max - EPSILON >= from;
	}

	private static double stop(double min, double max, double from, double way) {
		if (way > 0.0) {
			double gap = from - max;
			return max - EPSILON < from && gap >= -EPSILON ? Math.min(way, gap) : way;
		}
		double gap = from + 1.0 - min;
		return min + EPSILON >= from + 1.0 && gap <= EPSILON ? Math.max(way, gap) : way;
	}
}
