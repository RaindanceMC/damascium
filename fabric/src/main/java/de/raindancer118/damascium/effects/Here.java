package de.raindancer118.damascium.effects;

import de.raindancer118.damascium.Settings;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.levelgen.Heightmap;

/** What the effects have to know about the place and the moment, found out once per tick. */
final class Here {
	/** What happens at one of the places. It moves on afterwards, so nobody may keep it. */
	interface At {
		void happen(Here here, BlockPos.MutableBlockPos pos);
	}

	/** A tick never does more than that at places of one kind. */
	private static final int MOST_AT_ONCE = 48;

	private final Sites sites;
	/** Only valid while there is a {@link #level}. */
	Roofs roofs;
	private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
	Settings settings;
	ClientLevel level;
	/** The camera. */
	double x;
	double y;
	double z;
	/** In blocks. */
	int reach;
	/** 1 is usual, less if the player wants fewer particles or the computer does not keep up. */
	float amount;
	/** From 0 to 1. */
	float rain;
	/** From 0 at day to 1. */
	float night;
	/** Whether the camera is deep below the ground. */
	boolean isInCave;

	Here(Sites sites) {
		this.sites = sites;
	}

	void look(ClientLevel level, Camera camera, Settings settings, float amount) {
		if (this.level != level) {
			roofs = new Roofs(Roofs.of(level));
		}
		roofs.tick();
		this.level = level;
		this.settings = settings;
		this.amount = amount;
		var at = camera.getPosition();
		x = at.x;
		y = at.y;
		z = at.z;
		reach = settings.livingReach;
		rain = level.getRainLevel(1);
		float time = level.getTimeOfDay(1);
		// Begins when the sun has set
		night = level.dimensionType().hasSkyLight() && !level.dimensionType().hasFixedTime()
				? Math.clamp((-0.02F - Mth.cos(time * Mth.TWO_PI)) * 4, 0, 1)
				: 0;
		isInCave = level.getHeight(Heightmap.Types.MOTION_BLOCKING, Mth.floor(x), Mth.floor(z)) - y > 6
				&& level.getBrightness(LightLayer.SKY, pos.set(x, y, z)) == 0;
	}

	boolean isInReach(double x, double y, double z) {
		return distance(x, y, z) < (double) reach * reach;
	}

	/** Squared. */
	double distance(double x, double y, double z) {
		double stepX = x - this.x;
		double stepY = y - this.y;
		double stepZ = z - this.z;
		return stepX * stepX + stepY * stepY + stepZ * stepZ;
	}

	int count(Site site) {
		return sites.of(site).size();
	}

	/** @return one of them, see {@link BlockPos#asLong} */
	long place(Site site, int index) {
		return sites.of(site).getLong(index);
	}

	/** @param average how often it happens in this tick, at any of the places of this kind */
	void at(Site site, float average, At action) {
		var places = sites.of(site);
		if (places.isEmpty()) {
			return;
		}
		for (int times = Math.min(MOST_AT_ONCE, Chance.times(average * amount)); times > 0; times--) {
			pos.set(places.getLong(Chance.below(places.size())));
			if (isInReach(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5)) {
				action.happen(this, pos);
			}
		}
	}
}
