package de.raindancer118.damascium.world;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import net.minecraft.core.SectionPos;
import net.minecraft.util.AbortableIterationConsumer;
import net.minecraft.world.level.entity.EntityAccess;
import net.minecraft.world.level.entity.EntitySection;
import net.minecraft.world.phys.AABB;

/**
 * The sections with entities around a box. Minecraft searches a tree of all sections in the world for them, but they are few
 * and their names are known. Same sections, same order: see docs/proof/world.md, theorem 4. After Lithium (LGPL-3.0, CaffeineMC),
 * which looks them up directly as well.
 */
public final class NearbyEntities {
	/** With more sections to look up than this, the tree is no slower. */
	private static final int MOST = 128;

	/** How many of the entities in a section others may collide with. */
	public interface Counted {
		int damascium$solids();
	}

	private NearbyEntities() {}

	private static boolean isSmall(int fromX, int fromY, int fromZ, int toX, int toY, int toZ) {
		return toX - fromX < 32 && toY - fromY < 32 && toZ - fromZ < 32
				&& Math.max(0, toX - fromX + 1) * Math.max(0, toY - fromY + 1) * Math.max(0, toZ - fromZ + 1) <= MOST;
	}

	/** @return false if the box is too large, then nothing has happened yet */
	public static <T extends EntityAccess> boolean visit(Long2ObjectMap<EntitySection<T>> sections, AABB box,
			AbortableIterationConsumer<EntitySection<T>> visitor) {
		int fromX = SectionPos.posToSectionCoord(box.minX - 2), fromY = SectionPos.posToSectionCoord(box.minY - 4),
				fromZ = SectionPos.posToSectionCoord(box.minZ - 2);
		int toX = SectionPos.posToSectionCoord(box.maxX + 2), toY = SectionPos.posToSectionCoord(box.maxY),
				toZ = SectionPos.posToSectionCoord(box.maxZ + 2);
		if (!isSmall(fromX, fromY, fromZ, toX, toY, toZ)) {
			return false;
		}
		for (int x = fromX; x <= toX; x++) {
			// The tree sorts by the bits of the name: first z, then y, both with the negative ones last
			for (int turn = 0; turn < 2; turn++) {
				int lastZ = turn == 0 ? toZ : Math.min(toZ, -1);
				for (int z = turn == 0 ? Math.max(fromZ, 0) : fromZ; z <= lastZ; z++) {
					if (!visitColumn(sections, x, z, Math.max(fromY, 0), toY, visitor)
							|| !visitColumn(sections, x, z, fromY, Math.min(toY, -1), visitor)) {
						return true;
					}
				}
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

	/** @return false if certainly nothing {@link SolidEntities solid} touches the box */
	public static <T extends EntityAccess> boolean mayHaveSolids(Long2ObjectMap<EntitySection<T>> sections, AABB box) {
		int fromX = SectionPos.posToSectionCoord(box.minX - 2), fromY = SectionPos.posToSectionCoord(box.minY - 4),
				fromZ = SectionPos.posToSectionCoord(box.minZ - 2);
		int toX = SectionPos.posToSectionCoord(box.maxX + 2), toY = SectionPos.posToSectionCoord(box.maxY),
				toZ = SectionPos.posToSectionCoord(box.maxZ + 2);
		if (!isSmall(fromX, fromY, fromZ, toX, toY, toZ)) {
			return true;
		}
		for (int x = fromX; x <= toX; x++) {
			for (int z = fromZ; z <= toZ; z++) {
				for (int y = fromY; y <= toY; y++) {
					var section = sections.get(SectionPos.asLong(x, y, z));
					if (section != null && ((Counted) section).damascium$solids() > 0) {
						return true;
					}
				}
			}
		}
		return false;
	}
}
