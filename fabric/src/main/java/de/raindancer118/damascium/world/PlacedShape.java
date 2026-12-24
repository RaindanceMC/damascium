package de.raindancer118.damascium.world;

import it.unimi.dsi.fastutil.doubles.DoubleList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.ArrayVoxelShape;
import net.minecraft.world.phys.shapes.CubeVoxelShape;
import net.minecraft.world.phys.shapes.OffsetDoubleList;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The shape of a block somewhere in the world, with the same cells at the same places as {@link VoxelShape#move} makes. Finds out what
 * it touches and what it stops without new lists for each question. See docs/proof/world.md, lemma "shapes".
 */
final class PlacedShape extends VoxelShape {
	enum Touch {
		YES, NO,
		/** A matter of rounding, so only Minecraft can tell. */
		CLOSE
	}

	private static final double EPSILON = 1.0E-7;
	/** Minecraft brings together what is closer than its epsilon, and that can happen at both ends of a cell. */
	private static final double SURE = 3.0E-7;
	/** So many cells have a bit. */
	private static final int MANY = 32;

	private final VoxelShape own;
	private final int x;
	private final int y;
	private final int z;

	private PlacedShape(VoxelShape own, BlockPos pos) {
		super(own.shape);
		this.own = own;
		x = pos.getX();
		y = pos.getY();
		z = pos.getZ();
	}

	static VoxelShape at(VoxelShape own, BlockPos pos) {
		return isKnown(own) && !own.isEmpty() ? new PlacedShape(own, pos) : own.move(pos.getX(), pos.getY(), pos.getZ());
	}

	/** Shapes of other mods may see things in their own way. */
	private static boolean isKnown(VoxelShape own) {
		return own.getClass() == ArrayVoxelShape.class || own.getClass() == CubeVoxelShape.class;
	}

	@Override
	public DoubleList getCoords(Direction.Axis axis) {
		return new OffsetDoubleList(own.getCoords(axis), axis.choose(x, y, z));
	}

	/** @param box a single cell */
	static Touch touch(VoxelShape own, BlockPos pos, VoxelShape box) {
		var cells = own.shape;
		int sizeX = cells.getSize(Direction.Axis.X), sizeY = cells.getSize(Direction.Axis.Y), sizeZ = cells.getSize(Direction.Axis.Z);
		if (!isKnown(own) || box.isEmpty() || sizeX > MANY || sizeY > MANY || sizeZ > MANY) {
			return Touch.CLOSE;
		}
		long inX = reached(own, Direction.Axis.X, sizeX, pos.getX(), box);
		long inY = reached(own, Direction.Axis.Y, sizeY, pos.getY(), box);
		long inZ = reached(own, Direction.Axis.Z, sizeZ, pos.getZ(), box);
		boolean close = false;
		for (int x = 0; x < sizeX; x++) {
			for (int y = 0; y < sizeY && (inX >> x & 1) != 0; y++) {
				for (int z = 0; z < sizeZ && (inY >> y & 1) != 0; z++) {
					if ((inZ >> z & 1) != 0 && cells.isFull(x, y, z)) {
						if ((inX >> MANY + x & inY >> MANY + y & inZ >> MANY + z & 1) != 0) {
							return Touch.YES;
						}
						close = true;
					}
				}
			}
		}
		return close ? Touch.CLOSE : Touch.NO;
	}

	/**
	 * @return a bit for every cell that shares a piece of the axis with the box, and {@link #MANY} further up one for those where no
	 * rounding can take it away
	 */
	private static long reached(VoxelShape own, Direction.Axis axis, int size, int offset, VoxelShape box) {
		var coords = own.getCoords(axis);
		double min = box.min(axis), max = box.max(axis);
		long reached = 0;
		double from = coords.getDouble(0) + offset;
		for (int i = 0; i < size; i++) {
			double to = coords.getDouble(i + 1) + offset;
			double shared = Math.min(to, max) - Math.max(from, min);
			if (shared > 0.0) {
				reached |= (shared >= SURE ? 1L << MANY | 1 : 1) << i;
			}
			from = to;
		}
		return reached;
	}

	@Override
	public double collide(Direction.Axis axis, AABB box, double way) {
		if (Math.abs(way) < EPSILON) {
			return 0.0;
		}
		return switch (axis) {
			case X -> collide(axis, Direction.Axis.Y, Direction.Axis.Z, box, way);
			case Y -> collide(axis, Direction.Axis.Z, Direction.Axis.X, box, way);
			case Z -> collide(axis, Direction.Axis.X, Direction.Axis.Y, box, way);
		};
	}

	private double collide(Direction.Axis along, Direction.Axis second, Direction.Axis third, AABB box, double way) {
		int fromSecond = Math.max(0, cellAt(second, box.min(second) + EPSILON)),
				toSecond = Math.min(shape.getSize(second), cellAt(second, box.max(second) - EPSILON) + 1);
		int fromThird = Math.max(0, cellAt(third, box.min(third) + EPSILON)),
				toThird = Math.min(shape.getSize(third), cellAt(third, box.max(third) - EPSILON) + 1);
		if (fromSecond >= toSecond || fromThird >= toThird) {
			return way;
		}
		var coords = own.getCoords(along);
		int offset = along.choose(x, y, z);
		if (way > 0.0) {
			double front = box.max(along);
			for (int i = cellAt(along, front - EPSILON) + 1; i < shape.getSize(along); i++) {
				if (isAnyFull(along, i, fromSecond, toSecond, fromThird, toThird)) {
					double gap = coords.getDouble(i) + offset - front;
					return gap >= -EPSILON ? Math.min(way, gap) : way;
				}
			}
		} else {
			double front = box.min(along);
			for (int i = cellAt(along, front + EPSILON) - 1; i >= 0; i--) {
				if (isAnyFull(along, i, fromSecond, toSecond, fromThird, toThird)) {
					double gap = coords.getDouble(i + 1) + offset - front;
					return gap <= EPSILON ? Math.max(way, gap) : way;
				}
			}
		}
		return way;
	}

	/** @return -1 in front of the first cell, the number of cells behind the last one */
	private int cellAt(Direction.Axis axis, double place) {
		var coords = own.getCoords(axis);
		int offset = axis.choose(x, y, z), size = shape.getSize(axis), i = 0;
		while (i <= size && place >= coords.getDouble(i) + offset) {
			i++;
		}
		return i - 1;
	}

	private boolean isAnyFull(Direction.Axis along, int layer, int fromSecond, int toSecond, int fromThird, int toThird) {
		for (int second = fromSecond; second < toSecond; second++) {
			for (int third = fromThird; third < toThird; third++) {
				boolean full = switch (along) {
					case X -> shape.isFull(layer, second, third);
					case Y -> shape.isFull(third, layer, second);
					case Z -> shape.isFull(second, third, layer);
				};
				if (full) {
					return true;
				}
			}
		}
		return false;
	}
}
