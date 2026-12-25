package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import de.raindancer118.damascium.platform.Additions;
import de.raindancer118.damascium.shading.BlockMark;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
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

	private final MeshSink sink = new MeshSink();
	private final BlockMesher own = new BlockMesher(sink);
	private final Region.Cache cache = new Region.Cache();
	private final LiquidSurface surface = new LiquidSurface();
	private final RandomSource random = RandomSource.createNewThreadLocalInstance();
	private final BlockRenderDispatcher blocks = Minecraft.getInstance().getBlockRenderer();
	private final BlockEntityRenderDispatcher blockEntities = Minecraft.getInstance().getBlockEntityRenderDispatcher();
	/** See {@link Additions#draw}. */
	private final Function<RenderType, VertexConsumer> layers = this::begin;
	/** The layer of a block that does not name one. */
	private int usualLayer;

	/** What belongs to the section at hand besides its quads. */
	private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
	private final long[] opaque = new long[64];
	private LongSet aside;
	private final List<BlockEntity> local = new ArrayList<>();
	private final List<BlockEntity> global = new ArrayList<>();

	private VertexConsumer begin(RenderType type) {
		sink.begin(type == null ? usualLayer : Layer.of(type));
		return sink;
	}

	Mesh build(Region region, int sectionX, int sectionY, int sectionZ, Vec3 camera) {
		var mesh = new Mesh();
		region.open(cache);
		sink.start(region.style);
		Arrays.fill(opaque, 0);
		local.clear();
		global.clear();
		aside = Aside.now();
		int startX = sectionX << 4;
		int startY = sectionY << 4;
		int startZ = sectionZ << 4;
		boolean isDone = false;
		ModelBlockRenderer.enableCaching();
		try {
			for (int y = 0; y < 16; y++) {
				for (int z = 0; z < 16; z++) {
					for (int visible = region.visible(y, z); visible != 0; visible &= visible - 1) {
						int x = Integer.numberOfTrailingZeros(visible);
						pos.set(startX + x, startY + y, startZ + z);
						mesh.leaves |= build(region, x, y, z);
					}
					opaque[y << 2 | z >> 2] |= region.solid(y, z) << (z << 4);
				}
			}
			sink.closed(false);
			region.drawExtras(layers);
			mesh.grass = region.hasGrass();
			isDone = true;
		} finally {
			ModelBlockRenderer.clearCache();
			sink.finish(mesh, (float) (camera.x - startX), (float) (camera.y - startY), (float) (camera.z - startZ));
			if (!isDone) {
				mesh.free();
			}
		}
		mesh.sight = SectionSight.through(opaque);
		mesh.blockEntities = local.toArray(Mesh.NO_BLOCK_ENTITIES);
		mesh.globalBlockEntities = global.toArray(Mesh.NO_BLOCK_ENTITIES);
		return mesh;
	}

	/** @return whether the block has leaves */
	private boolean build(Region region, int x, int y, int z) {
		int index = Region.index(x, y, z);
		var traits = region.traits(index);
		if (traits.cell == 0 && !traits.solid && traits.state.isSolidRender(region, pos)) {
			opaque[y << 2 | z >> 2] |= 1L << (z << 4 | x);
		}
		try {
			draw(region, traits, index, x, y, z);
			if (traits.blockEntity) {
				var blockEntity = region.getBlockEntity(pos);
				if (blockEntity != null) {
					collect(blockEntity);
				}
			}
		} catch (RuntimeException | LinkageError failure) {
			sink.leak();
			if (BROKEN.add(traits.state)) {
				LoggerFactory.getLogger("Damascium").error("Cannot build {} at {}, it stays invisible", traits.state, pos.toShortString(),
						failure);
			}
		}
		return traits.leaves;
	}

	private void draw(Region region, BlockTraits traits, int index, int x, int y, int z) {
		if (traits.fluid && (MINECRAFTS_WAY || traits.plain || !region.isSubmerged(index))) {
			drawLiquid(region, traits, index, x, y, z);
		}
		if (aside != null && aside.contains(pos.asLong())) {
			sink.leak();
			return;
		}
		if (traits.model == null || traits.solid && !traits.plain && region.isBuried(index)) {
			return;
		}
		sink.mark(BlockMark.at(traits.mark, x, y, z));
		sink.closed(traits.solid);
		if (MINECRAFTS_WAY || traits.drawsItself) {
			sink.leak();
			usualLayer = traits.layer;
			var pose = new PoseStack();
			pose.translate(x, y, z);
			Additions.draw(blocks, traits.state, traits.model, pos, region, pose, random, layers);
		} else {
			sink.begin(traits.layer);
			own.build(region, traits, pos, index, x, y, z);
		}
	}

	private void drawLiquid(Region region, BlockTraits traits, int index, int x, int y, int z) {
		var fluid = traits.state.getFluidState();
		sink.begin(Layer.of(ItemBlockRenderTypes.getRenderLayer(fluid)));
		sink.mark(BlockMark.at(traits.liquidMark, x, y, z));
		sink.closed(false);
		var look = surface.of(region, traits, pos, index);
		if (look != null && look.sure) {
			sink.copies(look.quads, x, y, z);
			return;
		}
		sink.record(look != null);
		blocks.renderLiquid(pos, region, sink, traits.state, fluid);
		if (look != null) {
			surface.learn(look, pos, sink.recorded(x, y, z));
		}
	}

	private <T extends BlockEntity> void collect(T blockEntity) {
		var renderer = blockEntities.getRenderer(blockEntity);
		if (renderer != null && !FlywheelVisuals.take(blockEntity)) {
			(renderer.shouldRenderOffScreen(blockEntity) ? global : local).add(blockEntity);
		}
	}
}
