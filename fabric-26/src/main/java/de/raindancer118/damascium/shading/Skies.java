package de.raindancer118.damascium.shading;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.ARGB;
import net.minecraft.world.attribute.EnvironmentAttribute;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.phys.Vec3;

/** The sky in the words of 1.21.1, which packs know. Since 1.21.11 each place of the world says itself how its sky looks. */
final class Skies {
	private static final float WHOLE_TURN = 360;
	/** At what time the two dimensions without days stood still. */
	private static final long NOON = 6000;
	private static final long MIDNIGHT = 18000;

	private Skies() {}

	private static <T> T ask(EnvironmentAttribute<T> what, float partialTick) {
		return Minecraft.getInstance().gameRenderer.mainCamera().attributeProbe().getValue(what, partialTick);
	}

	/** @return 0 for a full moon, up to 7 */
	static int moonPhase() {
		return ask(EnvironmentAttributes.MOON_PHASE, 1).index();
	}

	/** @return 0 at noon, 0.5 at midnight, less than 1 */
	static float timeOfDay(float partialTick) {
		var level = Minecraft.getInstance().level;
		if (level.dimension() == Level.NETHER) {
			return 0.5F;
		}
		float turns = ask(EnvironmentAttributes.SUN_ANGLE, partialTick) / WHOLE_TURN;
		return turns - (float) Math.floor(turns);
	}

	/** @param now what it returns wherever there are days */
	static long fixedTime(ClientLevel level, long now) {
		if (level.dimension() == Level.NETHER) {
			return MIDNIGHT;
		}
		return level.dimension() == Level.END ? NOON : now;
	}

	/** The End has light from its sky by now, but packs know the End by having none. */
	static boolean hasLight(ClientLevel level) {
		return level.dimensionType().hasSkyLight() && level.dimensionType().skybox() != DimensionType.Skybox.END;
	}

	static float cloudHeight(float partialTick) {
		return ask(EnvironmentAttributes.CLOUD_HEIGHT, partialTick);
	}

	static Vec3 color(float partialTick) {
		var color = ask(EnvironmentAttributes.SKY_COLOR, partialTick);
		return new Vec3(color.x(), color.y(), color.z());
	}
}
