package de.raindancer118.damascium.quality;

import com.mojang.blaze3d.vertex.PoseStack;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Arrays;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SkyRenderer;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.MoonPhase;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FogType;

/** Methods of Minecraft that nobody else may call. Whoever gets to the drawing fails, there is nothing to draw with. */
final class Calls {
	private Calls() {}

	private static Object call(Object on, Class<?> declaring, String name, Object... values) throws Throwable {
		Method method = Arrays.stream(declaring.getDeclaredMethods())
				.filter(m -> m.getName().equals(name) && m.getParameterCount() == values.length).findFirst().orElseThrow();
		method.setAccessible(true);
		try {
			return method.invoke(on, values);
		} catch (InvocationTargetException failure) {
			throw failure.getCause();
		}
	}

	static void sunMoonAndStars(SkyRenderer sky) throws Throwable {
		call(sky, SkyRenderer.class, "renderSunMoonAndStars", new PoseStack(), 0F, 0F, 0F, MoonPhase.FULL_MOON, 1F, 1F);
	}

	static void sky(LevelRenderer renderer, LevelRenderState state) throws Throwable {
		state.cameraRenderState.fogType = FogType.ATMOSPHERIC;
		state.cameraRenderState.fogData = new FogData();
		call(renderer, LevelRenderer.class, "addSkyPass", null, state.cameraRenderState, null);
	}

	static void breaking(ClientLevel level, BlockState state) throws Throwable {
		level.addBreakingBlockEffect(BlockPos.ZERO, Direction.UP);
	}
}
