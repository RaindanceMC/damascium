package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.vertex.PoseStack;
import de.raindancer118.damascium.platform.Additions;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.block.model.BlockModelPart;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.SingleThreadedRandomSource;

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
		traits.model.collectParts(random, parts);
		var pose = new PoseStack();
		pose.translate(x, y, z);
		corners.start(traits.layer);
		new ModelBlockRenderer(region.style.models().colors()).tesselateBlock(region, parts, traits.state, pos, pose, corners, true,
				OverlayTexture.NO_OVERLAY);
		corners.finish();
	}
}
