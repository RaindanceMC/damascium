package de.raindancer118.damascium.effects;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import de.raindancer118.damascium.Settings;
import java.util.List;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;

/** Doors, trapdoors and fence gates turn around their hinge. How they collide changes at once, like in Minecraft. */
public final class Hinged extends Moving {
	private static final float TICKS = 5;
	private static final double SLIM = 0.3;
	/** Of a post, from the side of the block to its middle. */
	private static final double POST = 1 / 16.0;

	/**
	 * What turns, and around what.
	 *
	 * @param axis along the hinge
	 * @param x and y and z a point on it, within the block
	 * @param turn 90 or -90, from where it is now to where it was before
	 * @param side null for the whole block, or the half of it that lies there
	 */
	record Hinge(Axis axis, double x, double y, double z, float turn, Direction side) {}

	private final List<Hinge> hinges;
	/** How much of the way was still left when it turned around, usually all of it. */
	private final float start;

	private Hinged(BlockPos pos, BlockState state, List<Hinge> hinges, float start) {
		super(pos, state);
		this.hinges = hinges;
		this.start = start;
	}

	/** Before the terrain hears of it. */
	public static void changed(BlockGetter level, BlockPos pos, BlockState before, BlockState now) {
		if (before.getBlock() != now.getBlock() || before == now || !Settings.get().swingingDoors || !Effects.isRunning()
				|| !now.hasProperty(BlockStateProperties.OPEN)
				|| before.getValue(BlockStateProperties.OPEN) == now.getValue(BlockStateProperties.OPEN) || now.hasBlockEntity()
				|| !Effects.HERE.isInReach(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5)) {
			return;
		}
		if (!Effects.HERE.level.tickRateManager().runsNormally()) {
			// Time stands still, and the door would never arrive
			return;
		}
		List<Hinge> hinges;
		if (now.getBlock() instanceof FenceGateBlock) {
			hinges = ofGate(now);
		} else if (now.getBlock() instanceof DoorBlock || now.getBlock() instanceof TrapDoorBlock) {
			var hinge = between(before.getShape(level, pos).bounds(), now.getShape(level, pos).bounds());
			if (hinge == null) {
				return;
			}
			hinges = List.of(hinge);
		} else {
			return;
		}
		float start = 1;
		if (Movers.at(pos) instanceof Hinged moving && moving.step == Step.FREE) {
			// Turns around halfway
			start = 1 - moving.left(Movers.now(0));
		}
		Movers.add(new Hinged(pos, now, hinges, start));
	}

	/** @return the hinge of a slim block that has turned from one side to another, or null if it is something else */
	static Hinge between(AABB before, AABB now) {
		if (!before.intersects(now)) {
			return null;
		}
		var corner = before.intersect(now);
		double x = corner.getXsize();
		double y = corner.getYsize();
		double z = corner.getZsize();
		var middle = corner.getCenter();
		var from = now.getCenter().subtract(middle);
		var to = before.getCenter().subtract(middle);
		var cross = from.cross(to);
		if (y > SLIM && x < SLIM && z < SLIM) {
			return new Hinge(Axis.YP, middle.x, middle.y, middle.z, cross.y > 0 ? 90 : -90, null);
		}
		if (x > SLIM && y < SLIM && z < SLIM) {
			return new Hinge(Axis.XP, middle.x, middle.y, middle.z, cross.x > 0 ? 90 : -90, null);
		}
		return z > SLIM && x < SLIM && y < SLIM ? new Hinge(Axis.ZP, middle.x, middle.y, middle.z, cross.z > 0 ? 90 : -90, null) : null;
	}

	/** Both wings turn around their posts, to where the gate faces. */
	private static List<Hinge> ofGate(BlockState now) {
		var facing = now.getValue(FenceGateBlock.FACING);
		var side = facing.getClockWise();
		return List.of(ofWing(now, facing, side), ofWing(now, facing, side.getOpposite()));
	}

	private static Hinge ofWing(BlockState now, Direction facing, Direction side) {
		var closed = side.getOpposite();
		boolean isOpen = now.getValue(FenceGateBlock.OPEN);
		var from = isOpen ? facing : closed;
		var to = isOpen ? closed : facing;
		// Upwards part of the cross product
		int cross = from.getStepZ() * to.getStepX() - from.getStepX() * to.getStepZ();
		return new Hinge(Axis.YP, 0.5 + side.getStepX() * (0.5 - POST), 0.5, 0.5 + side.getStepZ() * (0.5 - POST), 90 * cross, side);
	}

	/** @return how much of a quarter turn is still to do, from 1 to 0 */
	private float left(float now) {
		float time = Math.clamp((now - since) / TICKS, 0, 1);
		// Starts quickly, and comes to rest softly
		float rest = 1 - time;
		return start * rest * rest * (1 + 2 * time);
	}

	@Override
	boolean isAtRest(float now) {
		return now - since >= TICKS || now < since;
	}

	@Override
	int parts() {
		return hinges.size();
	}

	@Override
	void place(int part, float now, PoseStack pose) {
		var hinge = hinges.get(part);
		pose.translate(hinge.x, hinge.y, hinge.z);
		pose.mulPose(hinge.axis.rotationDegrees(hinge.turn * left(now)));
		pose.translate(-hinge.x, -hinge.y, -hinge.z);
	}

	@Override
	BakedModel part(int part, BakedModel whole) {
		var side = hinges.get(part).side;
		return side == null ? whole : new Half(whole, side);
	}

	/** The quads of a model on one side of its middle. */
	private record Half(BakedModel whole, Direction side) implements BakedModel {
		private static final int VERTEX = 8;

		@Override
		public List<BakedQuad> getQuads(BlockState state, Direction direction, RandomSource random) {
			return whole.getQuads(state, direction, random).stream().filter(this::isHere).toList();
		}

		private boolean isHere(BakedQuad quad) {
			var vertices = quad.getVertices();
			float sum = 0;
			for (int corner = 0; corner < 4; corner++) {
				sum += side.getStepX() * (Float.intBitsToFloat(vertices[corner * VERTEX]) - 0.5F)
						+ side.getStepZ() * (Float.intBitsToFloat(vertices[corner * VERTEX + 2]) - 0.5F);
			}
			return sum > 0;
		}

		@Override
		public boolean useAmbientOcclusion() {
			return whole.useAmbientOcclusion();
		}

		@Override
		public boolean isGui3d() {
			return whole.isGui3d();
		}

		@Override
		public boolean usesBlockLight() {
			return whole.usesBlockLight();
		}

		@Override
		public boolean isCustomRenderer() {
			return whole.isCustomRenderer();
		}

		@Override
		public TextureAtlasSprite getParticleIcon() {
			return whole.getParticleIcon();
		}

		@Override
		public ItemTransforms getTransforms() {
			return whole.getTransforms();
		}

		@Override
		public ItemOverrides getOverrides() {
			return whole.getOverrides();
		}
	}
}
