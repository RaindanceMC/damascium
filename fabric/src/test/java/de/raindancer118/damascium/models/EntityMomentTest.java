package de.raindancer118.damascium.models;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.decoration.ArmorStand;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import sun.misc.Unsafe;

class EntityMomentTest {
	@BeforeAll
	static void start() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	@AfterAll
	static void forget() {
		EntityMoment.set(null, 0, 0, 0, 0, 0, 0);
	}

	/** Minecraft gives the angle of the wings to the model of a chicken instead of its age. */
	@Test
	void ageIsTheAge() throws ReflectiveOperationException {
		var field = Unsafe.class.getDeclaredField("theUnsafe");
		field.setAccessible(true);
		var mob = (ArmorStand) ((Unsafe) field.get(null)).allocateInstance(ArmorStand.class);
		mob.tickCount = 100;
		EntityMoment.set(mob, 0, 0, 100.5f, 0, 0, 0);
		assertEquals(100.5, EntityMoment.age());
		EntityMoment.set(mob, 0, 0, 0.3f, 0, 0, 0);
		assertEquals(100, EntityMoment.age(), 1);
	}
}
