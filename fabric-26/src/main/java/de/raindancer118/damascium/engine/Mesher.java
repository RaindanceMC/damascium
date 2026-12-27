package de.raindancer118.damascium.engine;

import de.raindancer118.damascium.shading.BlockMark;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.system.MemoryUtil;
import org.slf4j.LoggerFactory;

/** Turns the blocks of a section into a mesh. Each worker has its own. */
final class Mesher {
	/** Blocks of other mods that fail. Reported once, there may be thousands of them. */
	private static final Set<BlockState> BROKEN = ConcurrentHashMap.newKeySet();

	private final MeshSink sink = new MeshSink();
	private final BlockMesher own = new BlockMesher(sink);
	private final LiquidOutput pour = new LiquidOutput(sink);
	private final BlockOutput usual = new BlockOutput(sink);
	private BlockModels models;
	private final Region.Cache cache = new Region.Cache();
	private final LiquidSurface surface = new LiquidSurface();
	private final QuadShapes.Room room = new QuadShapes.Room();

	/** What belongs to the section at hand besides its quads. */
	private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
	private final long[] opaque = new long[64];
	private LongSet aside;
	private final List<BlockEntity> blockEntities = new ArrayList<>();

	Mesh build(Region region, int sectionX, int sectionY, int sectionZ, Vec3 camera) {
		if (models != region.style.models()) {
			models = region.style.models();
			pour.begin(models);
		}
		var mesh = new Mesh();
		region.open(cache);
		sink.start(region.style.pack() != null);
		mesh.grass = region.hasGrass();
		Arrays.fill(opaque, 0);
		blockEntities.clear();
		aside = Aside.now();
		int startX = sectionX << 4;
		int startY = sectionY << 4;
		int startZ = sectionZ << 4;
		boolean isDone = false;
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
			sink.mark(0);
			Extras.draw(region, sink);
			isDone = true;
		} finally {
			sink.finish(mesh, (float) (camera.x - startX), (float) (camera.y - startY), (float) (camera.z - startZ));
			if (!isDone) {
				mesh.free();
			}
		}
		if (mesh.quads != null) {
			mesh.quads = region.style.shapes().pack(mesh.quads, room);
			// Those of the shapes are enough
			MemoryUtil.memFree(mesh.boxes);
			mesh.boxes = null;
		}
		mesh.sight = SectionSight.through(opaque);
		mesh.blockEntities = blockEntities.toArray(Mesh.NO_BLOCK_ENTITIES);
		return mesh;
	}

	/** @return whether the block has leaves */
	private boolean build(Region region, int x, int y, int z) {
		int index = Region.index(x, y, z);
		var traits = region.traits(index);
		if (traits.blocksSight) {
			opaque[y << 2 | z >> 2] |= 1L << (z << 4 | x);
		}
		try {
			draw(region, traits, index, x, y, z);
			if (traits.blockEntity) {
				var blockEntity = region.getBlockEntity(pos);
				if (blockEntity != null) {
					blockEntities.add(blockEntity);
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
		if (traits.fluid && (traits.plain || !region.isSubmerged(index))) {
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
		if (traits.drawsItself) {
			sink.leak();
			usual.block(region, traits, pos, x, y, z);
		} else {
			own.build(region, traits, pos, index, x, y, z);
		}
	}

	private void drawLiquid(Region region, BlockTraits traits, int index, int x, int y, int z) {
		sink.mark(BlockMark.at(traits.liquidMark, x, y, z));
		sink.closed(false);
		var look = surface.of(region, traits, pos, index);
		if (look != null && look.sure) {
			sink.copies(traits.liquidLayer, look.quads, x, y, z);
			return;
		}
		sink.record(look != null);
		pour.liquid(region, pos, traits.state, traits.liquidLayer);
		if (look != null) {
			surface.learn(look, pos, sink.recorded(x, y, z));
		}
	}
}
