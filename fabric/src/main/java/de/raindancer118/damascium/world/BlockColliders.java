package de.raindancer118.damascium.world;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Cursor3D;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.CollisionGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Finds the blocks that a moving entity runs into, in the order of Minecraft's {@code BlockCollisions}. Most of them are full cubes, and
 * for
 * those neither the collision context of the entity nor the shape of its box has to be made. Theorem 3 of docs/proof/world.md.
 */
public final class BlockColliders {
	private static final double EPSILON = 1.0E-7;

	private final CollisionGetter level;
	private final Entity entity;
	private final AABB box;
	private final Cursor3D cursor;
	private final CollisionSweep sweep;
	/** Whether the entity may pass through full cubes, so that even those have to be asked for their shape. */
	private final boolean checksFullCubes;
	/** Where the sweep stopped. */
	private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
	/** The shape of the block there, not yet moved to its position. Null for a full cube. */
	private VoxelShape shape;
	/** Both are only made when a block other than a full cube asks for them. */
	private CollisionContext context;
	private VoxelShape boxShape;

	private BlockColliders(CollisionGetter level, Entity entity, AABB box) {
		this.level = level;
		this.entity = entity;
		this.box = box;
		cursor = new Cursor3D(Mth.floor(box.minX - EPSILON) - 1, Mth.floor(box.minY - EPSILON) - 1, Mth.floor(box.minZ - EPSILON) - 1,
				Mth.floor(box.maxX + EPSILON) + 1, Mth.floor(box.maxY + EPSILON) + 1, Mth.floor(box.maxZ + EPSILON) + 1);
		sweep = new CollisionSweep(level, cursor, box);
		checksFullCubes = VersionedQuestions.mayPassThroughCubes(entity);
	}

	/**
	 * Does the work of {@code Entity.collectColliders}.
	 *
	 * @param others shapes that come first in the result
	 * @return a new list of everything that may stop the entity inside the box, including the world border
	 */
	public static List<VoxelShape> collect(CollisionGetter level, Entity entity, AABB box, List<VoxelShape> others) {
		var colliders = new ArrayList<VoxelShape>(others.size() + 8);
		colliders.addAll(others);
		var border = level.getWorldBorder();
		if (entity != null && border.isInsideCloseToBorder(entity, box)) {
			colliders.add(border.getCollisionShape());
		}
		var blocks = new BlockColliders(level, entity, box);
		while (blocks.advance()) {
			var pos = blocks.pos;
			colliders.add(blocks.shape == null ? new PlacedCube(pos.getX(), pos.getY(), pos.getZ()) : PlacedShape.at(blocks.shape, pos));
		}
		return colliders;
	}

	/** @return the block that carries the entity: the nearest one, and among equally near ones the last in the order of positions */
	public static Optional<BlockPos> findSupporting(CollisionGetter level, Entity entity, AABB box) {
		BlockPos best = null;
		double bestDistance = Double.MAX_VALUE;
		var blocks = new BlockColliders(level, entity, box);
		while (blocks.advance()) {
			double distance = blocks.pos.distToCenterSqr(entity.position());
			if (distance < bestDistance || distance == bestDistance && (best == null || best.compareTo(blocks.pos) < 0)) {
				best = blocks.pos.immutable();
				bestDistance = distance;
			}
		}
		return Optional.ofNullable(best);
	}

	/** Moves {@link #pos} and {@link #shape} to the next collision. */
	private boolean advance() {
		while (sweep.advance()) {
			pos.set(cursor.nextX(), cursor.nextY(), cursor.nextZ());
			if (!checksFullCubes && sweep.isAtFullCube()) {
				shape = null;
				return true;
			}
			if (collides()) {
				return true;
			}
		}
		return false;
	}

	private boolean collides() {
		var state = sweep.stateAt(pos);
		int cursorType = cursor.getNextType();
		if (cursorType == Cursor3D.TYPE_FACE && !state.hasLargeCollisionShape()
				|| cursorType == Cursor3D.TYPE_EDGE && !state.is(Blocks.MOVING_PISTON)) {
			return false;
		}
		if (context == null) {
			context = entity == null ? CollisionContext.empty() : CollisionContext.of(entity);
		}
		shape = VersionedQuestions.collisionShape(state, level, pos, context);
		if (shape == Shapes.block()) {
			shape = null;
			return box.intersects(pos.getX(), pos.getY(), pos.getZ(), pos.getX() + 1.0, pos.getY() + 1.0, pos.getZ() + 1.0);
		}
		if (shape.isEmpty()) {
			return false;
		}
		if (boxShape == null) {
			boxShape = Shapes.create(box);
		}
		return switch (PlacedShape.contact(shape, pos, boxShape)) {
			case YES -> true;
			case NO -> false;
			case UNCERTAIN -> Shapes.joinIsNotEmpty(shape.move(pos.getX(), pos.getY(), pos.getZ()), boxShape, BooleanOp.AND);
		};
	}
}
