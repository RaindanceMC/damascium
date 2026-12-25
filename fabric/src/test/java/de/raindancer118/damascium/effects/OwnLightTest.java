package de.raindancer118.damascium.effects;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Proxy;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.Test;

class OwnLightTest {
	private static final BlockPos DOOR = new BlockPos(3, 64, -5);

	/** A wall to the east, glass to the west and air everywhere else. The light tells where somebody has asked for it. */
	private static BlockAndTintGetter world() {
		return (BlockAndTintGetter) Proxy.newProxyInstance(OwnLightTest.class.getClassLoader(), new Class<?>[] {BlockAndTintGetter.class},
				(self, method, arguments) -> {
					if (method.getReturnType() == int.class && arguments != null && arguments.length == 2) {
						return ((BlockPos) arguments[1]).getX();
					}
					int x = ((BlockPos) arguments[0]).getX() - DOOR.getX();
					return (x == 1 ? Blocks.STONE : x == -1 ? Blocks.GLASS : Blocks.AIR).defaultBlockState();
				});
	}

	@Test
	void isNotAsDarkAsTheWall() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		var light = new OwnLight(world(), DOOR);
		assertEquals(DOOR.getX(), light.getBrightness(LightLayer.SKY, DOOR.east()));
		assertEquals(DOOR.getX() - 1, light.getBrightness(LightLayer.SKY, DOOR.west()));
		assertEquals(DOOR.getX() + 1, light.getBrightness(LightLayer.SKY, DOOR.east().above()));
		assertEquals(DOOR.getX(), light.getBrightness(LightLayer.SKY, DOOR));
	}
}
