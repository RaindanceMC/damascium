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
 * The blocks a moving entity runs into, in the order of Minecraft's BlockCollisions. Most of them are full blocks, and for those
 * neither the entity nor the shape of the box have to be looked at. See docs/proof/world.md, theorem 3.
 */
public final class BlockColliders {
	private static final double EPSILON = 1.0E-7;

	private final CollisionGetter level;
	private final Entity entity;
	private final AABB box;
	private final Cursor3D cursor;
	private final CollisionSweep sweep;
	/** Whether even full blocks have to be asked. */
	private final boolean asksAll;
	private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
	private CollisionContext context;
	private VoxelShape boxShape;
	/** Where the block is does not count yet. Null for a full block. */
	private VoxelShape own;

	private BlockColliders(CollisionGetter level, Entity entity, AABB box) {
		this.level = level;
		this.entity = entity;
		this.box = box;
		cursor = new Cursor3D(Mth.floor(box.minX - EPSILON) - 1, Mth.floor(box.minY - EPSILON) - 1, Mth.floor(box.minZ - EPSILON) - 1,
				Mth.floor(box.maxX + EPSILON) + 1, Mth.floor(box.maxY + EPSILON) + 1, Mth.floor(box.maxZ + EPSILON) + 1);
		sweep = new CollisionSweep(level, cursor, box);
		asksAll = VersionedQuestions.mayPass(entity);
	}

	public static List<VoxelShape> around(CollisionGetter level, Entity entity, AABB box, List<VoxelShape> others) {
		var found = new ArrayList<VoxelShape>(others.size() + 8);
		found.addAll(others);
		var border = level.getWorldBorder();
		if (entity != null && border.isInsideCloseToBorder(entity, box)) {
			found.add(border.getCollisionShape());
		}
		var blocks = new BlockColliders(level, entity, box);
		while (blocks.next()) {
			found.add(blocks.own == null ? new PlacedCube(blocks.pos.getX(), blocks.pos.getY(), blocks.pos.getZ())
					: PlacedShape.at(blocks.own, blocks.pos));
		}
		return found;
	}

	/** @return the block below an entity that carries it: the nearest one, and the last by order of places if several are equally near */
	public static Optional<BlockPos> supporting(CollisionGetter level, Entity entity, AABB box) {
		BlockPos best = null;
		double nearest = Double.MAX_VALUE;
		var blocks = new BlockColliders(level, entity, box);
		while (blocks.next()) {
			double distance = blocks.pos.distToCenterSqr(entity.position());
			if (distance < nearest || distance == nearest && (best == null || best.compareTo(blocks.pos) < 0)) {
				best = blocks.pos.immutable();
				nearest = distance;
			}
		}
		return Optional.ofNullable(best);
	}

	private boolean next() {
		while (sweep.advance()) {
			pos.set(cursor.nextX(), cursor.nextY(), cursor.nextZ());
			if (!asksAll && sweep.isAtCube()) {
				own = null;
				return true;
			} else if (collides()) {
				return true;
			}
		}
		return false;
	}

	private boolean collides() {
		var state = sweep.state(pos);
		int edges = cursor.getNextType();
		if (edges == Cursor3D.TYPE_FACE && !state.hasLargeCollisionShape()
				|| edges == Cursor3D.TYPE_EDGE && !state.is(Blocks.MOVING_PISTON)) {
			return false;
		}
		if (context == null) {
			context = entity == null ? CollisionContext.empty() : CollisionContext.of(entity);
		}
		own = VersionedQuestions.shape(state, level, pos, context);
		if (own == Shapes.block()) {
			own = null;
			return box.intersects(pos.getX(), pos.getY(), pos.getZ(), pos.getX() + 1.0, pos.getY() + 1.0, pos.getZ() + 1.0);
		}
		if (own.isEmpty()) {
			return false;
		}
		if (boxShape == null) {
			boxShape = Shapes.create(box);
		}
		return switch (PlacedShape.touch(own, pos, boxShape)) {
			case YES -> true;
			case NO -> false;
			case CLOSE -> Shapes.joinIsNotEmpty(own.move(pos.getX(), pos.getY(), pos.getZ()), boxShape, BooleanOp.AND);
		};
	}
}
