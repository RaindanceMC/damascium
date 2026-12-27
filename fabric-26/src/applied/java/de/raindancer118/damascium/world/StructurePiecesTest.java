package de.raindancer118.damascium.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.raindancer118.damascium.Bare;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.TerrainAdjustment;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.structures.JigsawStructure;
import net.minecraft.world.level.levelgen.structure.structures.SwampHutStructure;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Whether a place is in a piece of a structure, for structures whose pieces lie still and for those that move them. */
class StructurePiecesTest {
	/** Counts how often somebody wants to know where it is. */
	static final class Piece extends StructurePiece {
		private int asked;

		Piece(BoundingBox box) {
			super(null, 0, box);
		}

		private BoundingBox box() {
			return boundingBox;
		}

		@Override
		public BoundingBox getBoundingBox() {
			asked++;
			return boundingBox;
		}

		@Override
		protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {}

		@Override
		public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource random,
				BoundingBox box, ChunkPos chunk, BlockPos reference) {}
	}

	@BeforeAll
	static void start() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	private static StructureStart start(Random random, List<Piece> pieces) {
		for (int i = 0; i < 40; i++) {
			int x = random.nextInt(100), y = random.nextInt(40), z = random.nextInt(100);
			pieces.add(new Piece(new BoundingBox(x, y, z, x + random.nextInt(30), y + random.nextInt(12), z + random.nextInt(30))));
		}
		// Makes the box of the whole larger than its pieces
		var settings = new Structure.StructureSettings(null, null, null, TerrainAdjustment.BEARD_THIN);
		var structure = new JigsawStructure(settings, null, 1, null, false);
		return new StructureStart(structure, new ChunkPos(0, 0), 0, new PiecesContainer(List.copyOf(pieces)));
	}

	@Test
	void findsThePiecesMinecraftFinds() {
		var random = new Random(25);
		var manager = new StructureManager(null, null, null);
		int inside = 0, unasked = 0;
		for (int round = 0; round < 20; round++) {
			var pieces = new ArrayList<Piece>();
			var start = start(random, pieces);
			var whole = start.getBoundingBox();
			for (int i = 0; i < 500; i++) {
				var pos = new BlockPos(random.nextInt(160) - 20, random.nextInt(80) - 20, random.nextInt(160) - 20);
				boolean expected = pieces.stream().anyMatch(piece -> piece.box().isInside(pos));
				pieces.forEach(piece -> piece.asked = 0);
				assertEquals(expected, manager.structureHasPieceAt(pos, start), pos::toString);
				inside += expected ? 1 : 0;
				if (!whole.isInside(pos)) {
					assertTrue(pieces.stream().allMatch(piece -> piece.asked == 0), "asked for pieces outside of the whole");
					unasked++;
				}
			}
		}
		assertTrue(inside > 100 && unasked > 1000, inside + " and " + unasked);
	}

	/** Its pieces move when they are built, and the whole box does not know. */
	@Test
	void asksThePiecesOfOldStructures() {
		var moved = new Piece(new BoundingBox(0, 0, 0, 4, 4, 4));
		var structure = new SwampHutStructure(new Structure.StructureSettings(null, null, null, TerrainAdjustment.NONE));
		var start = new StructureStart(structure, new ChunkPos(0, 0), 0, new PiecesContainer(List.of(moved)));
		Bare.put(start, StructureStart.class, BoundingBox.class, new BoundingBox(0, 0, 0, 4, 4, 4));
		moved.move(0, 20, 0);
		assertTrue(new StructureManager(null, null, null).structureHasPieceAt(new BlockPos(1, 21, 1), start));
	}
}
