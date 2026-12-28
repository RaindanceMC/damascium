package de.raindancer118.damascium;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.device.GpuDevice;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.ARGB;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.animal.equine.Llama;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.BlockAndLightGetter;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.WoolCarpetBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.TagValueOutput;

/** Like {@link Version}, for what has been the same since 26.2. */
public final class Game {
	/** Whether what is near has the larger depth. */
	public static final boolean NEAR_IS_LARGE = false;
	/** Whether the driver gets shaders as they are written. It wants to be told on both sides what has to be invariant. */
	public static final boolean PLAIN_SHADERS = true;
	/** For buffers that draws come from. Minecraft has no word for it yet, and OpenGL does not ask. */
	public static final int USAGE_DRAWS = 0;
	/** All that tell how light a place is. */
	public static final List<Class<?>> LIGHT = List.of(LevelRenderer.class, LevelRenderer.BrightnessGetter.class);

	private Game() {}

	/** @return the most bytes one buffer can have. OpenGL knows no limit, only whether it worked */
	public static long largestBuffer(GpuDevice device) {
		return Long.MAX_VALUE;
	}

	/** What does the work behind Minecraft's own checks. */
	public static Object backend(GpuDevice device) {
		return device.backend;
	}

	/** The whole buffer, to be written. */
	public static GpuBuffer.MappedView map(GpuBuffer buffer) {
		return RenderSystem.getDevice().createCommandEncoder().mapBuffer(buffer, false, true);
	}

	/** Light in a place, together with what the block itself has. */
	public static int light(BlockAndLightGetter level, BlockState state, BlockPos pos) {
		return LevelRenderer.getLightCoords(LevelRenderer.BrightnessGetter.DEFAULT, level, state, pos);
	}

	/** @return the colour of a pixel with red in the lowest byte */
	public static int pixel(NativeImage image, int x, int y) {
		return ARGB.toABGR(image.getPixel(x, y));
	}

	/** @return the colour that a layer of a block gets from its biome, or -1 */
	public static int tint(BlockState state, BlockAndTintGetter level, BlockPos pos, int layer) {
		var source = Minecraft.getInstance().getBlockColors().getTintSource(state, layer);
		return source == null ? -1 : source.colorInWorld(state, level, pos) | 0xFF000000;
	}

	/** @return whether a block looks as if there was full light everywhere */
	public static boolean glows(BlockState state, BlockGetter level, BlockPos pos) {
		return state.emissiveRendering(level, pos);
	}

	/** @return for how many more ticks a mob is angry */
	public static int angerLeft(NeutralMob mob) {
		return (int) Math.max(0, mob.getPersistentAngerEndTime() - mob.level().getGameTime());
	}

	/** @return 0 for a full moon, up to 7 */
	public static int moonPhase(Entity viewer) {
		return viewer.level().environmentAttributes().getValue(EnvironmentAttributes.MOON_PHASE, viewer.position()).index();
	}

	/** @return the color of the carpet on a llama, or null */
	public static DyeColor carpet(Llama llama) {
		return llama.getBodyArmorItem().getItem() instanceof BlockItem item && item.getBlock() instanceof WoolCarpetBlock carpet
				? carpet.getColor()
				: null;
	}

	/** @return all that an entity would save */
	public static CompoundTag save(Entity entity) {
		var all = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, entity.registryAccess());
		entity.saveWithoutId(all);
		return all.buildResult();
	}

	public static Camera camera(Minecraft game) {
		return game.gameRenderer.getMainCamera();
	}

	public static boolean isHudHidden(Minecraft game) {
		return game.options.hideGui;
	}

	public static void hideHud(Minecraft game, boolean isHidden) {
		game.options.hideGui = isHidden;
	}

	/** Moves the sun until the server says what time it is. */
	public static void setDayTime(ClientLevel level, long ticks) {
		level.dimensionType().defaultClock().map(level.clockManager()::getInstance).filter(clock -> clock.totalTicks != ticks)
				.ifPresent(clock -> {
					clock.totalTicks = ticks;
					level.environmentAttributes().invalidateTickCache();
				});
	}

	public static void show(Minecraft game, Screen screen) {
		game.setScreen(screen);
	}

	/** Gives all blocks other models. They only show up where the terrain is built again. */
	public static void replaceModels(Minecraft game, Map<BlockState, BlockStateModel> models) {
		game.getModelManager().getBlockStateModelSet().modelByState = models;
	}

	/** Has all of the terrain built again. */
	public static void rebuild(Minecraft game) {
		game.levelRenderer.allChanged();
	}

	/** The option for vsync does not know that the adaptive one is something else. */
	public static void renewVsync(Minecraft game, boolean isOn) {
		game.getWindow().updateVsync(isOn);
	}
}
