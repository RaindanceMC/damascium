package de.raindancer118.damascium.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.raindancer118.damascium.Bare;
import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.monster.Shulker;
import net.minecraft.world.entity.vehicle.boat.Boat;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Only with the mixins, because without them nobody could tell whether another mod changes the rules for all entities. */
class SolidEntitiesTest {
	@BeforeAll
	static void minecraft() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	@Test
	void knowsWhoIsSolid() {
		var solid = List.of(Boat.class, Shulker.class, EnderDragon.class);
		for (var type : List.of(Boat.class, Shulker.class, EnderDragon.class, Cow.class)) {
			assertEquals(solid.contains(type), SolidEntities.isSolid(Bare.make(type)), type.getName());
		}
		assertTrue(SolidEntities.hasOwnRule(Bare.make(Boat.class)));
		assertFalse(SolidEntities.hasOwnRule(Bare.make(Cow.class)));
	}
}
