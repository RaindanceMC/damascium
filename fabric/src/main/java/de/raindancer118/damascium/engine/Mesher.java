package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import de.raindancer118.damascium.platform.Additions;
import de.raindancer118.damascium.shading.BlockMark;
import java.util.ArrayList;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.slf4j.LoggerFactory;

/** Turns the blocks of a section into a mesh. Each worker has its own. */
final class Mesher {
	/** Lets Minecraft light the blocks and draw the clouds, for comparing the pictures. */
	static final boolean MINECRAFTS_WAY = Boolean.getBoolean("damascium.minecraftsWay");

	/** Blocks of other mods that fail. Reported once, there may be thousands of them. */
	private static final Set<BlockState> BROKEN = ConcurrentHashMap.newKeySet();

	private final MeshSink sink;
	private final BlockMesher own;
	/** See {@link Additions#draw}. */
	private final Function<RenderType, VertexConsumer> layers;
	private int usual;
	private final Region.Cache cache = new Region.Cache();
	private final LiquidSurface surface = new LiquidSurface();
	private final RandomSource random = RandomSource.createNewThreadLocalInstance();
	private final BlockRenderDispatcher blocks = Minecraft.getInstance().getBlockRenderer();
	private final BlockEntityRenderDispatcher blockEntities = Minecraft.getInstance().getBlockEntityRenderDispatcher();

	Mesher() {
		sink = new MeshSink();
		own = new BlockMesher(sink);
		layers = type -> {
			sink.begin(type == null ? usual : Layer.of(type));
			return sink;
		};
	}

	Mesh build(Region region, int sectionX, int sectionY, int sectionZ, Vec3 camera) {
		var mesh = new Mesh();
		region.open(cache);
		sink.start(region.style);
		int startX = sectionX << 4;
		int startY = sectionY << 4;
		int startZ = sectionZ << 4;
		var pos = new BlockPos.MutableBlockPos();
		var opaque = new long[64];
		var local = new ArrayList<BlockEntity>();
		var global = new ArrayList<BlockEntity>();
		boolean done = false;
		ModelBlockRenderer.enableCaching();
		try {
			for (int y = 0; y < 16; y++) {
				for (int z = 0; z < 16; z++) {
					opaque[y << 2 | z >> 2] |= region.solid(y, z) << (z << 4);
					int first = ((y + Region.BORDER) * Region.SIZE + z + Region.BORDER) * Region.SIZE + Region.BORDER;
					for (int visible = region.visible(y, z); visible != 0; visible &= visible - 1) {
						int x = Integer.numberOfTrailingZeros(visible);
						int index = first + x;
						var traits = region.traits(index);
						mesh.leaves |= traits.leaves;
						pos.set(startX + x, startY + y, startZ + z);
						if (traits.cell == 0 && !traits.solid && traits.state.isSolidRender(region, pos)) {
							opaque[y << 2 | z >> 2] |= 1L << (z << 4 | x);
						}
						try {
							block(region, traits, pos, index, x, y, z);
							if (traits.blockEntity) {
								var blockEntity = region.getBlockEntity(pos);
								if (blockEntity != null) {
									collect(blockEntity, local, global);
								}
							}
						} catch (RuntimeException | LinkageError failure) {
							sink.leak();
							if (BROKEN.add(traits.state)) {
								LoggerFactory.getLogger("Damascium").error("Cannot build {} at {}, it stays invisible", traits.state,
										pos.toShortString(), failure);
							}
						}
					}
				}
			}
			sink.closed(false);
			region.drawExtras(layers);
			done = true;
		} finally {
			ModelBlockRenderer.clearCache();
			sink.finish(mesh, (float) (camera.x - startX), (float) (camera.y - startY), (float) (camera.z - startZ));
			if (!done) {
				mesh.free();
			}
		}
		mesh.sight = SectionSight.through(opaque);
		mesh.blockEntities = local.toArray(Mesh.NO_BLOCK_ENTITIES);
		mesh.globalBlockEntities = global.toArray(Mesh.NO_BLOCK_ENTITIES);
		return mesh;
	}

	private void block(Region region, BlockTraits traits, BlockPos pos, int index, int x, int y, int z) {
		if (traits.fluid && (MINECRAFTS_WAY || traits.plain || !region.isSubmerged(index))) {
			var fluid = traits.state.getFluidState();
			sink.begin(Layer.of(ItemBlockRenderTypes.getRenderLayer(fluid)));
			sink.mark(BlockMark.at(traits.liquidMark, x, y, z));
			sink.closed(false);
			var look = surface.of(region, traits, pos, index);
			if (look != null && look.sure) {
				sink.copies(look.quads, x, y, z);
			} else {
				sink.record(look != null);
				blocks.renderLiquid(pos, region, sink, traits.state, fluid);
				if (look != null) {
					surface.learn(look, pos, sink.recorded(x, y, z));
				}
			}
		}
		if (traits.model == null || traits.solid && !traits.plain && region.isBuried(index)) {
			return;
		}
		sink.mark(BlockMark.at(traits.mark, x, y, z));
		sink.closed(traits.solid);
		if (MINECRAFTS_WAY || traits.drawsItself) {
			sink.leak();
			usual = traits.layer;
			var pose = new PoseStack();
			pose.translate(x, y, z);
			Additions.draw(blocks, traits.state, traits.model, pos, region, pose, random, layers);
		} else {
			sink.begin(traits.layer);
			own.build(region, traits, pos, index, x, y, z);
		}
	}

	private <T extends BlockEntity> void collect(T blockEntity, ArrayList<BlockEntity> local, ArrayList<BlockEntity> global) {
		var renderer = blockEntities.getRenderer(blockEntity);
		if (renderer != null && !FlywheelVisuals.take(blockEntity)) {
			(renderer.shouldRenderOffScreen(blockEntity) ? global : local).add(blockEntity);
		}
	}
}
