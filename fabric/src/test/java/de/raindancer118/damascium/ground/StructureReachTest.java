package de.raindancer118.damascium.ground;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Random;
import net.minecraft.world.level.levelgen.Beardifier;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.TerrainAdjustment;
import net.minecraft.world.level.levelgen.structure.pools.JigsawJunction;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import org.junit.jupiter.api.Test;

/** docs/proof/ground.md, theorem 14. */
class StructureReachTest {
	private static final int AROUND = 40;

	/** What the two kinds of ground around a piece add, straight from Minecraft. */
	private final Method bury = formula("getBuryContribution", double.class, double.class, double.class);
	private final Method beard = formula("getBeardContribution", int.class, int.class, int.class, int.class);

	private static Method formula(String name, Class<?>... parameters) {
		try {
			var formula = Beardifier.class.getDeclaredMethod(name, parameters);
			formula.setAccessible(true);
			return formula;
		} catch (NoSuchMethodException other) {
			throw new AssertionError(other);
		}
	}

	/** The same sum as in {@link Beardifier#compute}, with nothing left out. */
	private double everything(List<Beardifier.Rigid> pieces, List<JigsawJunction> junctions, int x, int y, int z)
			throws ReflectiveOperationException {
		double sum = 0;
		for (var piece : pieces) {
			var box = piece.box();
			int aside = Math.max(0, Math.max(box.minX() - x, x - box.maxX()));
			int ahead = Math.max(0, Math.max(box.minZ() - z, z - box.maxZ()));
			int ground = box.minY() + piece.groundLevelDelta();
			int up = y - ground;
			sum += switch (piece.terrainAdjustment()) {
				case NONE -> 0;
				case BURY -> (double) bury.invoke(null, (double) aside, up / 2.0, (double) ahead);
				case BEARD_THIN -> (double) beard.invoke(null, aside, up, ahead, up) * 0.8;
				case BEARD_BOX -> (double) beard.invoke(null, aside, Math.max(0, Math.max(ground - y, y - box.maxY())), ahead, up) * 0.8;
				case ENCAPSULATE -> {
					int above = Math.max(0, Math.max(box.minY() - y, y - box.maxY()));
					yield (double) bury.invoke(null, aside / 2.0, above / 2.0, ahead / 2.0) * 0.8;
				}
			};
		}
		for (var junction : junctions) {
			int up = y - junction.getSourceGroundY();
			sum += (double) beard.invoke(null, x - junction.getSourceX(), up, z - junction.getSourceZ(), up) * 0.4;
		}
		return sum;
	}

	private static int near(Random random) {
		return random.nextInt(2 * AROUND) - AROUND;
	}

	@Test
	void leavesOutNothingThatMatters() throws ReflectiveOperationException {
		Planet.prepare();
		var random = new Random(14);
		int skipped = 0;
		int touched = 0;
		for (int round = 0; round < 3000; round++) {
			var pieces = new ObjectArrayList<Beardifier.Rigid>();
			var junctions = new ObjectArrayList<JigsawJunction>();
			for (int i = random.nextInt(4); i > 0; i--) {
				int x = near(random);
				int y = near(random);
				int z = near(random);
				var box = new BoundingBox(x, y, z, x + random.nextInt(20), y + random.nextInt(20), z + random.nextInt(20));
				pieces.add(new Beardifier.Rigid(box, TerrainAdjustment.values()[random.nextInt(5)], random.nextInt(9) - 4));
			}
			for (int i = random.nextInt(4); i > 0; i--) {
				junctions.add(new JigsawJunction(near(random), near(random), near(random), 0, StructureTemplatePool.Projection.RIGID));
			}
			var structures = new Beardifier(pieces.iterator(), junctions.iterator());
			for (int i = 0; i < 40; i++) {
				int x = near(random);
				int y = near(random);
				int z = near(random);
				double expected = everything(pieces, junctions, x, y, z);
				assertEquals(Double.doubleToRawLongBits(expected),
						Double.doubleToRawLongBits(structures.compute(new DensityFunction.SinglePointContext(x, y, z))));
				int width = 1 + random.nextInt(8);
				int height = 1 + random.nextInt(16);
				boolean isNear = ((StructureReach.Owner) (Object) structures).damascium$reach().touches(x - random.nextInt(width),
						y - random.nextInt(height), z - random.nextInt(width), width, height);
				assertTrue(isNear || expected == 0);
				skipped += isNear ? 0 : 1;
				touched += expected == 0 ? 0 : 1;
			}
		}
		assertTrue(skipped > 10_000 && touched > 5_000, skipped + " skipped, " + touched + " touched");
	}
}
