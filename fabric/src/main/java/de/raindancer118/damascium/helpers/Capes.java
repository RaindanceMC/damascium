package de.raindancer118.damascium.helpers;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.helpers.Cloth.Air;
import de.raindancer118.damascium.helpers.Cloth.Side;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.level.Level;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Capes that hang, swing and fold like cloth, see {@link Cloth}. Only for the render thread. */
public final class Capes {
	private static final float PIXEL = 1 / 16F;
	/** The game's own cape is a whole pixel thick, which is more like a board. */
	private static final float HALF_THICK = 0.28F * PIXEL;
	private static final float TEXTURE_WIDTH = 64;
	private static final float TEXTURE_HEIGHT = 32;
	/** In blocks. Farther away nobody sees that a cape is a board. */
	private static final double REACH = 32;
	private static final int FORGOTTEN_AFTER = 100;

	/** The cape of one player. */
	private static final class Cape {
		final Cloth cloth = new Cloth();
		final Side[] sides = {new Side(), new Side(), new Side(), new Side()};
		/** The points as the wearer's model has them, and what stands out there. */
		final float[] places = new float[3 * Cloth.POINTS];
		final float[] normals = new float[3 * Cloth.POINTS];
		long lastSeen;
		boolean hasShape;
	}

	private static final Map<Integer, Cape> CAPES = new HashMap<>();
	private static final Matrix4f TO_MODEL = new Matrix4f();
	private static final Vector3f POINT = new Vector3f();
	private static Level level;
	/** Whose cape comes next. */
	private static AbstractClientPlayer wearer;
	private static float partialTick;

	private Capes() {}

	/** The next cape is that of this player. */
	public static void wear(AbstractClientPlayer player, float partialTick) {
		wearer = player;
		Capes.partialTick = partialTick;
	}

	/**
	 * @param pose already turned for the cape of the game
	 * @return whether the cape is drawn, otherwise Minecraft should do it
	 */
	public static boolean draw(PlayerModel<?> model, PoseStack pose, VertexConsumer to, int light, int overlay) {
		var player = wearer;
		wearer = null;
		if (!Settings.get().bendingCapes || player == null) {
			return false;
		}
		if (player.level() != level) {
			level = player.level();
			CAPES.clear();
		}
		var cape = CAPES.computeIfAbsent(player.getId(), id -> new Cape());
		pose.popPose();
		boolean isDrawn = move(cape, player, model, pose) || cape.hasShape;
		if (isDrawn) {
			write(cape, pose.last(), to, light, overlay);
		}
		pose.pushPose();
		return isDrawn;
	}

	/** @return false if this is no picture of the player in the world, as in the inventory, or if it is too far away */
	private static boolean move(Cape cape, AbstractClientPlayer player, PlayerModel<?> model, PoseStack pose) {
		var camera = Minecraft.getInstance().getEntityRenderDispatcher().camera;
		if (camera == null) {
			return false;
		}
		var eye = camera.getPosition();
		var body = pose.last().pose();
		var stands = player.getPosition(partialTick);
		float size = player.getScale();
		double x = body.m30() + eye.x;
		double y = body.m31() + eye.y;
		double z = body.m32() + eye.z;
		float scale = (float) Math.cbrt(Math.abs(body.determinant3x3()));
		if (Math.abs(scale / size - 1) > 0.25 || stands.distanceToSqr(x, y, z) > 9 * size * size
				|| stands.distanceToSqr(eye) > REACH * REACH) {
			return false;
		}
		boolean hasArmor = !player.getItemBySlot(EquipmentSlot.CHEST).isEmpty();
		boolean hasTrousers = !player.getItemBySlot(EquipmentSlot.LEGS).isEmpty();
		float thick = HALF_THICK / PIXEL + 0.05F;
		// The back first, whose upper edge is where the cloth hangs
		part(cape.sides[0], pose, model.body).box(5, 0.2F, 12, 2 + thick + (hasArmor ? 1.1F : 0.25F));
		part(cape.sides[1], pose, model.head).box(4.5F, -8.5F, 0, 4.5F + thick);
		part(cape.sides[2], pose, model.rightLeg).box(2.4F, 0, 12, 2 + thick + (hasTrousers ? 0.6F : 0.25F));
		part(cape.sides[3], pose, model.leftLeg).box(2.4F, 0, 12, 2 + thick + (hasTrousers ? 0.6F : 0.25F));

		cape.lastSeen = player.level().getGameTime();
		cape.cloth.moveOn(player.tickCount + (double) partialTick, x, y, z, cape.sides, air(player));
		body.invertAffine(TO_MODEL);
		var places = cape.cloth.places();
		var normals = cape.cloth.normals();
		for (int at = 0; at < places.length; at += 3) {
			// Places count from the wearer, which is where the model begins
			TO_MODEL.transformDirection(places[at], places[at + 1], places[at + 2], POINT);
			set(cape.places, at);
			TO_MODEL.transformDirection(normals[at], normals[at + 1], normals[at + 2], POINT).normalize();
			set(cape.normals, at);
		}
		if (!cape.hasShape) {
			cape.hasShape = true;
			long now = cape.lastSeen;
			CAPES.values().removeIf(other -> now - other.lastSeen > FORGOTTEN_AFTER);
		}
		return true;
	}

	private static void set(float[] to, int at) {
		to[at] = POINT.x;
		to[at + 1] = POINT.y;
		to[at + 2] = POINT.z;
	}

	/** Where a part of the body is, along the axes of the world and from the wearer. */
	private static Side part(Side side, PoseStack pose, ModelPart part) {
		pose.pushPose();
		part.translateAndRotate(pose);
		side.place.set(pose.last().pose());
		pose.popPose();
		var body = pose.last().pose();
		side.place.m30(side.place.m30() - body.m30());
		side.place.m31(side.place.m31() - body.m31());
		side.place.m32(side.place.m32() - body.m32());
		return side;
	}

	/** A breath of wind that comes and goes, and more of it when the weather is bad. */
	private static Air air(AbstractClientPlayer player) {
		if (player.isInWater()) {
			return new Air(0, 0, 0, true);
		}
		var level = player.level();
		if (!level.canSeeSky(player.blockPosition())) {
			return Air.STILL;
		}
		double time = (player.tickCount + partialTick) / 20.0;
		double strength = 0.55 + 0.35 * Math.sin(time * 0.61) + 0.25 * Math.sin(time * 1.7 + 1) + 2.2 * level.getRainLevel(partialTick);
		double way = 0.7 + 0.5 * Math.sin(time * 0.13);
		return new Air((float) (Math.cos(way) * strength), 0, (float) (Math.sin(way) * strength), false);
	}

	/**
	 * The outer side, the lining, and the narrow edges between them, all with the places that the texture of a cape has for them. The first
	 * column hangs from the right shoulder, so from behind it is on the right.
	 */
	private static void write(Cape cape, PoseStack.Pose pose, VertexConsumer to, int light, int overlay) {
		var pen = new Pen(cape, pose, to, light, overlay);
		int leftmost = Cloth.COLUMNS - 1;
		int bottom = Cloth.ROWS - 1;
		for (int row = 0; row < bottom; row++) {
			float up = 1 + 16F * row / bottom;
			float down = 1 + 16F * (row + 1) / bottom;
			int first = row * Cloth.COLUMNS;
			for (int column = 0; column < leftmost; column++) {
				float right = 10F * column / leftmost;
				float left = 10F * (column + 1) / leftmost;
				int at = first + column;
				int below = at + Cloth.COLUMNS;
				pen.side(1, at + 1, below + 1, below, at, 11 - left, up, 11 - right, down);
				pen.side(-1, at, below, below + 1, at + 1, 12 + right, up, 12 + left, down);
			}
			pen.edge(first + leftmost, -1, first + leftmost + Cloth.COLUMNS, first + leftmost - 1, 0, up, 1, down);
			pen.edge(first, 1, first + Cloth.COLUMNS, first + 1, 11, up, 12, down);
		}
		int last = bottom * Cloth.COLUMNS;
		for (int column = 0; column < leftmost; column++) {
			float right = 10F * column / leftmost;
			float left = 10F * (column + 1) / leftmost;
			pen.hem(column + 1, column, column + Cloth.COLUMNS, 11 - left, 11 - right);
			pen.hem(last + column, last + column + 1, last + column - Cloth.COLUMNS, 21 - right, 21 - left);
		}
	}

	private record Pen(Cape cape, PoseStack.Pose pose, VertexConsumer to, int light, int overlay) {
		/** @param side 1 for the outer one, -1 for the lining */
		private void put(int point, int side, float u, float v, float normalX, float normalY, float normalZ) {
			int at = 3 * point;
			float off = side * HALF_THICK;
			to.addVertex(pose, cape.places[at] + off * cape.normals[at], cape.places[at + 1] + off * cape.normals[at + 1],
					cape.places[at + 2] + off * cape.normals[at + 2])
					.setColor(-1)
					.setUv(u / TEXTURE_WIDTH, v / TEXTURE_HEIGHT)
					.setOverlay(overlay)
					.setLight(light)
					.setNormal(pose, normalX, normalY, normalZ);
		}

		/**
		 * The corners as somebody sees them who looks at this side, from the upper left one against the clock. All have the same normal,
		 * because shader packs often take that of one corner for a whole triangle, and then both halves would be lit differently.
		 */
		void side(int side, int first, int second, int third, int fourth, float left, float up, float right, float down) {
			POINT.set(0);
			addNormal(first);
			addNormal(second);
			addNormal(third);
			addNormal(fourth);
			POINT.mul(side).normalize();
			float x = POINT.x;
			float y = POINT.y;
			float z = POINT.z;
			put(first, side, left, up, x, y, z);
			put(second, side, left, down, x, y, z);
			put(third, side, right, down, x, y, z);
			put(fourth, side, right, up, x, y, z);
		}

		private void addNormal(int point) {
			POINT.add(cape.normals[3 * point], cape.normals[3 * point + 1], cape.normals[3 * point + 2]);
		}

		/**
		 * @param side which one is on the left for somebody who looks at the edge
		 * @param inside a neighbour, away from which the edge looks
		 */
		void edge(int upper, int side, int lower, int inside, float left, float up, float right, float down) {
			lookAwayFrom(inside, upper);
			float x = POINT.x;
			float y = POINT.y;
			float z = POINT.z;
			put(upper, side, left, up, x, y, z);
			put(lower, side, left, down, x, y, z);
			put(lower, -side, right, down, x, y, z);
			put(upper, -side, right, up, x, y, z);
		}

		/** The upper or lower edge. */
		void hem(int from, int next, int inside, float left, float right) {
			lookAwayFrom(inside, from);
			float x = POINT.x;
			float y = POINT.y;
			float z = POINT.z;
			put(from, -1, left, 0, x, y, z);
			put(from, 1, left, 1, x, y, z);
			put(next, 1, right, 1, x, y, z);
			put(next, -1, right, 0, x, y, z);
		}

		private void lookAwayFrom(int inside, int point) {
			POINT.set(cape.places[3 * point] - cape.places[3 * inside], cape.places[3 * point + 1] - cape.places[3 * inside + 1],
					cape.places[3 * point + 2] - cape.places[3 * inside + 2]).normalize();
		}
	}
}
