package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import de.raindancer118.damascium.platform.Additions;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.block.model.BlockModelPart;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.SingleThreadedRandomSource;
import net.neoforged.neoforge.client.config.NeoForgeClientConfig;

/** Takes the quads of blocks from Minecraft, if they {@link Additions#drawsItself draw themselves}. */
final class BlockOutput {
	private final LiquidOutput corners;
	private final List<BlockModelPart> parts = new ArrayList<>();
	private final RandomSource random = new SingleThreadedRandomSource(0);

	BlockOutput(MeshSink sink) {
		corners = new LiquidOutput(sink);
	}

	void block(Region region, BlockTraits traits, BlockPos pos, int x, int y, int z) {
		parts.clear();
		random.setSeed(traits.state.getSeed(pos));
		traits.model.collectParts(region, pos, traits.state, random, parts);
		var pose = new PoseStack();
		pose.translate(x, y, z);
		var blocks = new ModelBlockRenderer(region.style.models().colors());
		if (!parts.isEmpty()) {
			pose.translate(traits.state.getOffset(pos));
			if (region.style.smoothLight() && maySmooth(region, traits.state, pos)) {
				blocks.tesselateWithAO(region, parts, traits.state, pos, pose, this::next, true, OverlayTexture.NO_OVERLAY);
			} else {
				blocks.tesselateWithoutAO(region, parts, traits.state, pos, pose, this::next, true, OverlayTexture.NO_OVERLAY);
			}
		}
		corners.finish();
	}

	/** Like {@link ModelBlockRenderer#tesselateBlock}, which asks the options of the game instead of {@link MeshStyle}. */
	private boolean maySmooth(Region region, BlockState state, BlockPos pos) {
		return NeoForgeClientConfig.INSTANCE.handleAmbientOcclusionPerPart.getAsBoolean()
				|| parts.getFirst().ambientOcclusion().toBoolean(state.getLightEmission(region, pos) == 0);
	}

	/** Every part of a model may have a layer of its own. */
	private VertexConsumer next(ChunkSectionLayer layer) {
		corners.finish();
		corners.start(Layer.of(layer));
		return corners;
	}
}
