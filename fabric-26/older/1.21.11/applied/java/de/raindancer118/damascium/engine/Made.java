package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.IndexType;
import de.raindancer118.damascium.Bare;
import de.raindancer118.damascium.Lately;
import java.util.function.BiConsumer;
import java.util.stream.Collectors;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;
import net.minecraft.client.renderer.GlobalSettingsUniform;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.chunk.SectionCompiler;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;

/** What {@link Passes} needs from the game, which has it in another shape before 26.1. */
final class Made {
	private static final class Nothing implements BlockEntityRenderer<BlockEntity, BlockEntityRenderState> {
		@Override
		public BlockEntityRenderState createRenderState() {
			return new BlockEntityRenderState();
		}

		@Override
		public void submit(BlockEntityRenderState state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {}
	}

	private Made() {}

	/** Leaves out no block entity. That is up to {@link VisibleBlockEntities} in our engine. */
	static BlockEntityRenderDispatcher allBlockEntities() {
		var dispatcher = Bare.make(BlockEntityRenderDispatcher.class);
		var nothing = new Nothing();
		Bare.put(dispatcher, BlockEntityRenderDispatcher.class, "renderers",
				BuiltInRegistries.BLOCK_ENTITY_TYPE.stream().collect(Collectors.toMap(type -> type, type -> nothing)));
		return dispatcher;
	}

	static SectionCompiler compiler(boolean smooth, BlockModels models) {
		// Those two ask the game
		ItemBlockRenderTypes.setCutoutLeaves(models.holes());
		var game = Bare.make(Minecraft.class);
		var options = Bare.make(Options.class);
		Bare.put(options, Options.class, "ambientOcclusion", OptionInstance.createBoolean("smooth", smooth));
		Bare.put(game, Minecraft.class, "options", options);
		try {
			var instance = Minecraft.class.getDeclaredField("instance");
			instance.setAccessible(true);
			instance.set(null, game);
		} catch (ReflectiveOperationException impossible) {
			throw new AssertionError(impossible);
		}
		var renderer = new BlockRenderDispatcher(models.blocks(), null, models.colors());
		renderer.liquidBlockRenderer = models.fluids();
		return new SectionCompiler(renderer, allBlockEntities());
	}

	static RenderPass.Draw<GpuBufferSlice[]> draw(GpuBuffer corners, GpuBuffer order, IndexType type, int count,
			BiConsumer<GpuBufferSlice[], RenderPass.UniformUploader> bind) {
		return new RenderPass.Draw<>(0, corners, order, type, 0, count, bind);
	}

	static void look(GlobalSettingsUniform globals, Vec3 camera) {
		globals.update(Canvas.SIZE, Canvas.SIZE, 0, 0, DeltaTracker.ZERO, 0, Lately.camera(camera), false);
	}
}
