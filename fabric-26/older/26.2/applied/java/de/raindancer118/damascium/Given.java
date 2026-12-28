package de.raindancer118.damascium;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.pipeline.ShaderSource;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import de.raindancer118.damascium.vulkan.Software;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.ShaderManager;
import net.minecraft.client.renderer.WeatherEffectRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.state.level.WeatherRenderState;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.VanillaPackResourcesBuilder;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.InactiveProfiler;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;

/** What tests take from the game, which has it in another place or shape before 26.3. */
public final class Given {
	private Given() {}

	/** What comes with the game. */
	public static MultiPackResourceManager files() {
		var info = new PackLocationInfo("test", Component.literal("test"), PackSource.BUILT_IN, Optional.empty());
		return new MultiPackResourceManager(PackType.CLIENT_RESOURCES,
				List.of(new VanillaPackResourcesBuilder().exposeNamespace("minecraft").pushJarResources().build(info)));
	}

	/** @return Minecraft's, and ours as the game finds them */
	public static ShaderSource shaders(ResourceManager files) {
		try {
			var manager = Bare.make(ShaderManager.class);
			var prepare = ShaderManager.class.getDeclaredMethod("prepare", ResourceManager.class, ProfilerFiller.class);
			prepare.setAccessible(true);
			var cache = Class.forName(ShaderManager.class.getName() + "$CompilationCache").getDeclaredConstructor(ShaderManager.class,
					ShaderManager.Configs.class);
			cache.setAccessible(true);
			var all = cache.newInstance(manager, prepare.invoke(manager, files, InactiveProfiler.INSTANCE));
			var get = all.getClass().getMethod("getShaderSource", Identifier.class, ShaderType.class);
			get.setAccessible(true);
			return (id, type) -> {
				try {
					return (String) get.invoke(all, id, type);
				} catch (ReflectiveOperationException failure) {
					throw new AssertionError(failure);
				}
			};
		} catch (ReflectiveOperationException failure) {
			throw new AssertionError(failure);
		}
	}

	/** Has everything ready that draws the landscape behind the menus. */
	public static void menus(ResourceManager files) {
		RenderSystem.getDevice().precompilePipeline(RenderPipelines.PANORAMA, shaders(files));
	}

	/** @return a square one with colors only */
	public static RenderTarget window(int size) {
		return new TextureTarget("window", size, size, false, Software.COLOR);
	}

	public static HolderLookup.Provider registries() {
		return VanillaRegistries.createLookup();
	}

	/** What the attributes of a dimension or a biome have as a color. */
	public static int color(int rgb) {
		return rgb;
	}

	public static Block redGlass() {
		return Blocks.STAINED_GLASS.red();
	}

	public static Block banner() {
		return Blocks.BANNER.pick(DyeColor.WHITE);
	}

	/** The way Minecraft does it. */
	public static void unpack(LevelChunk chunk, ClientboundLevelChunkPacketData from) {
		chunk.replaceWithPacketData(from.getReadBuffer(), from.getHeightmaps(),
				from.getBlockEntitiesTagsConsumer(chunk.getPos().x(), chunk.getPos().z()));
	}

	/**
	 * @param isGlobal whether the game wants the ones that are drawn from everywhere now.
	 * @return null if there is nothing to draw
	 */
	public static BlockEntityRenderState extract(BlockEntityRenderDispatcher dispatcher, BlockEntity block, boolean isGlobal) {
		return dispatcher.tryExtractRenderState(block, 0, null, isGlobal);
	}

	public static void rain(WeatherEffectRenderer renderer, WeatherRenderState into) {
		extractRain(renderer, null, into);
	}

	public static void extractRain(WeatherEffectRenderer renderer, ClientLevel level, WeatherRenderState into) {
		renderer.extractRenderState(level, 0, Vec3.ZERO, into);
	}

	/** Tells the renderer that the view is known now and the rain is about to be drawn. */
	public static void prepareRain(WeatherEffectRenderer renderer, WeatherRenderState state) {
		renderer.render(Vec3.ZERO, state);
	}
}
