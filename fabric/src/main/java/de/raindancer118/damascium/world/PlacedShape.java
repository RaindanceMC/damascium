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
 * The collision shape of a block at a position in the world, with the same cells at the same places as {@link VoxelShape#move} makes. Finds
 * out what it touches and what it stops without making new coordinate lists for each question. Lemma "shapes" of docs/proof/world.md.
 */
final class PlacedShape extends VoxelShape {
	/** What {@link #contact} finds out about two shapes. */
	enum Contact {
		YES, NO,
		/** A matter of rounding, so only Minecraft can tell. */
		UNCERTAIN
	}

	private static final double EPSILON = 1.0E-7;
	/** Minecraft merges coordinates that are closer than its epsilon, and that can happen at both ends of a cell. */
	private static final double CERTAIN_OVERLAP = 3.0E-7;
	/** {@link #overlapBits} has two bits for each cell of an axis. */
	private static final int MAX_CELLS = 32;

	private final VoxelShape original;
	private final int x;
	private final int y;
	private final int z;

	private PlacedShape(VoxelShape original, BlockPos pos) {
		super(original.shape);
		this.original = original;
		x = pos.getX();
		y = pos.getY();
		z = pos.getZ();
	}

	static VoxelShape at(VoxelShape original, BlockPos pos) {
		return isVanilla(original) && !original.isEmpty() ? new PlacedShape(original, pos)
				: original.move(pos.getX(), pos.getY(), pos.getZ());
	}

	/** Shape classes of other mods may compute collisions in another way. */
	private static boolean isVanilla(VoxelShape shape) {
		return shape.getClass() == ArrayVoxelShape.class || shape.getClass() == CubeVoxelShape.class;
	}

	@Override
	public DoubleList getCoords(Direction.Axis axis) {
		return new OffsetDoubleList(original.getCoords(axis), axis.choose(x, y, z));
	}

	/**
	 * @param shape the shape of a block, not yet moved to {@code pos}
	 * @param box a shape with a single cell
	 * @return whether they have a piece in common
	 */
	static Contact contact(VoxelShape shape, BlockPos pos, VoxelShape box) {
		var cells = shape.shape;
		int sizeX = cells.getSize(Direction.Axis.X), sizeY = cells.getSize(Direction.Axis.Y), sizeZ = cells.getSize(Direction.Axis.Z);
		if (!isVanilla(shape) || box.isEmpty() || sizeX > MAX_CELLS || sizeY > MAX_CELLS || sizeZ > MAX_CELLS) {
			return Contact.UNCERTAIN;
		}
		long bitsX = overlapBits(shape, Direction.Axis.X, sizeX, pos.getX(), box);
		long bitsY = overlapBits(shape, Direction.Axis.Y, sizeY, pos.getY(), box);
		long bitsZ = overlapBits(shape, Direction.Axis.Z, sizeZ, pos.getZ(), box);
		boolean isClose = false;
		for (int x = 0; x < sizeX; x++) {
			for (int y = 0; y < sizeY && (bitsX >> x & 1) != 0; y++) {
				for (int z = 0; z < sizeZ && (bitsY >> y & 1) != 0; z++) {
					if ((bitsZ >> z & 1) != 0 && cells.isFull(x, y, z)) {
						if ((bitsX >> MAX_CELLS + x & bitsY >> MAX_CELLS + y & bitsZ >> MAX_CELLS + z & 1) != 0) {
							return Contact.YES;
						}
						isClose = true;
					}
				}
			}
		}
		return isClose ? Contact.UNCERTAIN : Contact.NO;
	}

	/**
	 * @return a bit for every cell that shares a piece of the axis with the box, and {@link #MAX_CELLS} further up one for those where no
	 * rounding can take it away
	 */
	private static long overlapBits(VoxelShape shape, Direction.Axis axis, int size, int offset, VoxelShape box) {
		var coords = shape.getCoords(axis);
		double min = box.min(axis), max = box.max(axis);
		long bits = 0;
		double start = coords.getDouble(0) + offset;
		for (int i = 0; i < size; i++) {
			double end = coords.getDouble(i + 1) + offset;
			double shared = Math.min(end, max) - Math.max(start, min);
			if (shared > 0.0) {
				bits |= (shared >= CERTAIN_OVERLAP ? 1L << MAX_CELLS | 1 : 1) << i;
			}
			start = end;
		}
		return bits;
	}

	@Override
	public double collide(Direction.Axis axis, AABB box, double distance) {
		if (Math.abs(distance) < EPSILON) {
			return 0.0;
		}
		return switch (axis) {
			case X -> collide(axis, Direction.Axis.Y, Direction.Axis.Z, box, distance);
			case Y -> collide(axis, Direction.Axis.Z, Direction.Axis.X, box, distance);
			case Z -> collide(axis, Direction.Axis.X, Direction.Axis.Y, box, distance);
		};
	}

	/** Goes from the box through the layers of cells along the axis until one has a full cell in front of the box. */
	private double collide(Direction.Axis along, Direction.Axis second, Direction.Axis third, AABB box, double distance) {
		int fromSecond = Math.max(0, cellAt(second, box.min(second) + EPSILON));
		int toSecond = Math.min(shape.getSize(second), cellAt(second, box.max(second) - EPSILON) + 1);
		int fromThird = Math.max(0, cellAt(third, box.min(third) + EPSILON));
		int toThird = Math.min(shape.getSize(third), cellAt(third, box.max(third) - EPSILON) + 1);
		if (fromSecond >= toSecond || fromThird >= toThird) {
			return distance;
		}
		var coords = original.getCoords(along);
		int offset = along.choose(x, y, z);
		if (distance > 0.0) {
			double front = box.max(along);
			for (int i = cellAt(along, front - EPSILON) + 1; i < shape.getSize(along); i++) {
				if (isAnyFull(along, i, fromSecond, toSecond, fromThird, toThird)) {
					double gap = coords.getDouble(i) + offset - front;
					return gap >= -EPSILON ? Math.min(distance, gap) : distance;
				}
			}
		} else {
			double front = box.min(along);
			for (int i = cellAt(along, front + EPSILON) - 1; i >= 0; i--) {
				if (isAnyFull(along, i, fromSecond, toSecond, fromThird, toThird)) {
					double gap = coords.getDouble(i + 1) + offset - front;
					return gap <= EPSILON ? Math.max(distance, gap) : distance;
				}
			}
		}
		return distance;
	}

	/** @return -1 in front of the first cell, the number of cells behind the last one */
	private int cellAt(Direction.Axis axis, double coordinate) {
		var coords = original.getCoords(axis);
		int offset = axis.choose(x, y, z);
		int size = shape.getSize(axis);
		int i = 0;
		while (i <= size && coordinate >= coords.getDouble(i) + offset) {
			i++;
		}
		return i - 1;
	}

	private boolean isAnyFull(Direction.Axis along, int layer, int fromSecond, int toSecond, int fromThird, int toThird) {
		for (int second = fromSecond; second < toSecond; second++) {
			for (int third = fromThird; third < toThird; third++) {
				boolean isFull = switch (along) {
					case X -> shape.isFull(layer, second, third);
					case Y -> shape.isFull(third, layer, second);
					case Z -> shape.isFull(second, third, layer);
				};
				if (isFull) {
					return true;
				}
			}
		}
		return false;
	}
}
