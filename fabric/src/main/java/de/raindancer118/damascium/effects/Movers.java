package de.raindancer118.damascium.effects;

import com.mojang.blaze3d.vertex.PoseStack;
import de.raindancer118.damascium.engine.Aside;
import de.raindancer118.damascium.engine.Engine;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/**
 * Takes blocks out of the terrain while they move, draws them, and puts them back. Only with the terrain of Damascium, because it has to
 * leave them out.
 */
public final class Movers {
	/** Each is a few quads more in every frame. */
	private static final int MOST = 96;
	/** In ticks. If the terrain is not ready by then, it is out of view. */
	private static final float LONGEST_WAIT = 10;

	private static final List<Moving> ALL = new ArrayList<>();
	private static final RandomSource RANDOM = RandomSource.create();

	private Movers() {}

	static boolean isPossible() {
		return Engine.current() != null;
	}

	/** @return what moves right now, to look at */
	static List<Moving> all() {
		return ALL;
	}

	/** @return what moves there, or null */
	static Moving at(BlockPos pos) {
		for (var moving : ALL) {
			if (moving.pos.equals(pos)) {
				return moving;
			}
		}
		return null;
	}

	/** Takes the place of whatever moves there already. */
	static boolean add(Moving moving) {
		if (!isPossible()) {
			return false;
		}
		var before = at(moving.pos);
		if (before != null) {
			// The terrain does not have it any more, or at least knows about it
			moving.step = before.step == Moving.Step.RETURNING ? Moving.Step.LEAVING : before.step;
			ALL.remove(before);
		} else if (ALL.size() >= MOST) {
			return false;
		}
		moving.since = now(0);
		ALL.add(moving);
		tellTerrain();
		rebuild(moving.pos);
		return true;
	}

	static void clear() {
		if (!ALL.isEmpty()) {
			var before = List.copyOf(ALL);
			ALL.clear();
			tellTerrain();
			before.forEach(moving -> rebuild(moving.pos));
		}
	}

	private static void tellTerrain() {
		var positions = new LongOpenHashSet();
		for (var moving : ALL) {
			if (moving.step != Moving.Step.RETURNING) {
				positions.add(moving.pos.asLong());
			}
		}
		Aside.set(positions);
	}

	private static void rebuild(BlockPos pos) {
		var engine = Engine.current();
		if (engine != null) {
			engine.sectionChanged(SectionPos.blockToSectionCoord(pos.getX()), SectionPos.blockToSectionCoord(pos.getY()),
					SectionPos.blockToSectionCoord(pos.getZ()), true);
		}
	}

	/** In ticks of the world, starts again after some days. */
	static float now(float partialTick) {
		return Wind.time() + partialTick;
	}

	/** Once per tick. */
	static void tick(ClientLevel level) {
		if (ALL.isEmpty()) {
			return;
		}
		if (!isPossible()) {
			clear();
			return;
		}
		boolean isChanged = false;
		for (int i = ALL.size() - 1; i >= 0; i--) {
			var moving = ALL.get(i);
			if (level.getBlockState(moving.pos) != moving.state) {
				// Whatever changed it has the terrain built anew
				ALL.remove(i);
				isChanged = true;
				rebuild(moving.pos);
			}
		}
		if (isChanged) {
			tellTerrain();
		}
	}

	/**
	 * Takes the next step if it is time for it.
	 * @return whether the terrain still shows the block, or does so again
	 */
	private static boolean isInTerrain(Moving moving, Engine engine, float now) {
		boolean isBuilt = engine.isUpToDate(moving.pos) || Math.abs(now - moving.since) > LONGEST_WAIT;
		switch (moving.step) {
			case LEAVING -> {
				if (!isBuilt) {
					return true;
				}
				moving.step = Moving.Step.FREE;
				moving.since = now;
			}
			case FREE -> {
				if (moving.isAtRest(now)) {
					moving.step = Moving.Step.RETURNING;
					moving.since = now;
					tellTerrain();
					rebuild(moving.pos);
				}
			}
			case RETURNING -> {
				return isBuilt;
			}
		}
		return false;
	}

	/** Between the block entities. */
	public static void draw(MultiBufferSource buffers, Vec3 camera, float partialTick, Runnable next) {
		if (ALL.isEmpty()) {
			return;
		}
		var engine = Engine.current();
		var level = Minecraft.getInstance().level;
		if (engine == null || level == null || level != Effects.HERE.level) {
			return;
		}
		float now = now(partialTick);
		var pose = new PoseStack();
		var blocks = Minecraft.getInstance().getBlockRenderer();
		boolean isChanged = false;
		for (int i = ALL.size() - 1; i >= 0; i--) {
			var moving = ALL.get(i);
			if (isInTerrain(moving, engine, now)) {
				if (moving.step == Moving.Step.RETURNING) {
					ALL.remove(i);
					isChanged = true;
				}
				continue;
			}
			if (!engine.mayShow(moving.pos.getX() + 0.5, moving.pos.getY() + 0.5, moving.pos.getZ() + 0.5, 1.5F)) {
				continue;
			}
			var whole = blocks.getBlockModel(moving.state);
			var around = new OwnLight(level, moving.pos);
			for (int part = 0; part < moving.parts(); part++) {
				next.run();
				pose.pushPose();
				pose.translate(moving.pos.getX() - camera.x, moving.pos.getY() - camera.y, moving.pos.getZ() - camera.z);
				if (moving.step == Moving.Step.FREE) {
					moving.place(part, now, pose);
				}
				blocks.getModelRenderer().tesselateBlock(around, moving.part(part, whole), moving.state, moving.pos, pose,
						buffers.getBuffer(ItemBlockRenderTypes.getMovingBlockRenderType(moving.state)), false, RANDOM,
						moving.state.getSeed(moving.pos), OverlayTexture.NO_OVERLAY);
				pose.popPose();
			}
		}
		if (isChanged) {
			tellTerrain();
		}
	}
}
