package de.raindancer118.damascium.world;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import net.minecraft.core.SectionPos;
import net.minecraft.util.AbortableIterationConsumer;
import net.minecraft.world.level.entity.EntityAccess;
import net.minecraft.world.level.entity.EntitySection;
import net.minecraft.world.phys.AABB;

/**
 * Finds the sections with entities around a box. Minecraft searches a sorted tree with all sections of the world, but the few positions in
 * question are known and can be looked up directly. The sections come in the same order. Theorem 4 of docs/proof/world.md. Lithium
 * (LGPL-3.0, CaffeineMC) looks them up directly as well.
 */
public final class NearbyEntities {
	/** With more sections to look up than this, the tree is no slower. */
	private static final int MAX_SECTIONS = 128;
	private static final int MAX_SECTIONS_PER_AXIS = 32;
	/** Entities belong to the section of their feet. Minecraft expects them to reach at most this far out of it. */
	private static final double SIDE_MARGIN_BLOCKS = 2.0;
	private static final double HEIGHT_MARGIN_BLOCKS = 4.0;

	/** Implemented by {@code EntitySection}. */
	public interface Counted {
		/** @return how many {@link SolidEntities solid} entities are in the section */
		int damascium$solidCount();
	}

	private NearbyEntities() {}

	/** @return false if the box is too large, then nothing has happened yet */
	public static <T extends EntityAccess> boolean visit(Long2ObjectMap<EntitySection<T>> sections, AABB box,
			AbortableIterationConsumer<EntitySection<T>> visitor) {
		int fromX = section(box.minX - SIDE_MARGIN_BLOCKS), toX = section(box.maxX + SIDE_MARGIN_BLOCKS);
		int fromY = section(box.minY - HEIGHT_MARGIN_BLOCKS), toY = section(box.maxY);
		int fromZ = section(box.minZ - SIDE_MARGIN_BLOCKS), toZ = section(box.maxZ + SIDE_MARGIN_BLOCKS);
		if (!isSmall(fromX, fromY, fromZ, toX, toY, toZ)) {
			return false;
		}
		for (int x = fromX; x <= toX; x++) {
			// The tree sorts by the bits of the key: first z, then y, both with the negative values last
			if (!visitRow(sections, x, Math.max(fromZ, 0), toZ, fromY, toY, visitor)
					|| !visitRow(sections, x, fromZ, Math.min(toZ, -1), fromY, toY, visitor)) {
				return true;
			}
		}
		return true;
	}

	/** @return false if the visitor does not want to see any more sections */
	private static <T extends EntityAccess> boolean visitRow(Long2ObjectMap<EntitySection<T>> sections, int x, int fromZ, int toZ,
			int fromY, int toY, AbortableIterationConsumer<EntitySection<T>> visitor) {
		for (int z = fromZ; z <= toZ; z++) {
			if (!visitColumn(sections, x, z, Math.max(fromY, 0), toY, visitor)
					|| !visitColumn(sections, x, z, fromY, Math.min(toY, -1), visitor)) {
				return false;
			}
		}
		return true;
	}

	private static <T extends EntityAccess> boolean visitColumn(Long2ObjectMap<EntitySection<T>> sections, int x, int z, int fromY, int toY,
			AbortableIterationConsumer<EntitySection<T>> visitor) {
		for (int y = fromY; y <= toY; y++) {
			var section = sections.get(SectionPos.asLong(x, y, z));
			if (section != null && !section.isEmpty() && section.getStatus().isAccessible() && visitor.accept(section).shouldAbort()) {
				return false;
			}
		}
		return true;
	}

	/** @return false if certainly no {@link SolidEntities solid} entity touches the box */
	public static <T extends EntityAccess> boolean mayHaveSolids(Long2ObjectMap<EntitySection<T>> sections, AABB box) {
		int fromX = section(box.minX - SIDE_MARGIN_BLOCKS), toX = section(box.maxX + SIDE_MARGIN_BLOCKS);
		int fromY = section(box.minY - HEIGHT_MARGIN_BLOCKS), toY = section(box.maxY);
		int fromZ = section(box.minZ - SIDE_MARGIN_BLOCKS), toZ = section(box.maxZ + SIDE_MARGIN_BLOCKS);
		if (!isSmall(fromX, fromY, fromZ, toX, toY, toZ)) {
			return true;
		}
		for (int x = fromX; x <= toX; x++) {
			for (int z = fromZ; z <= toZ; z++) {
				for (int y = fromY; y <= toY; y++) {
					var section = sections.get(SectionPos.asLong(x, y, z));
					if (section != null && ((Counted) section).damascium$solidCount() > 0) {
						return true;
					}
				}
			}
		}
		return false;
	}

	private static int section(double block) {
		return SectionPos.posToSectionCoord(block);
	}

	private static boolean isSmall(int fromX, int fromY, int fromZ, int toX, int toY, int toZ) {
		return toX - fromX < MAX_SECTIONS_PER_AXIS && toY - fromY < MAX_SECTIONS_PER_AXIS && toZ - fromZ < MAX_SECTIONS_PER_AXIS
				&& Math.max(0, toX - fromX + 1) * Math.max(0, toY - fromY + 1) * Math.max(0, toZ - fromZ + 1) <= MAX_SECTIONS;
	}
}
