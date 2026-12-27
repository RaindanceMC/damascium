package de.raindancer118.damascium.helpers;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.helpers.Cloth.Air;
import de.raindancer118.damascium.helpers.Cloth.Side;
import de.raindancer118.damascium.shading.Shading;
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
			CapeMesh.write(cape.places, cape.normals, Shading.roundsFaces(), pose.last(), to, light, overlay);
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
		float thick = CapeMesh.HALF_THICK / PIXEL + 0.05F;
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
}
