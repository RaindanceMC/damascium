package de.raindancer118.damascium.looks;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.MultiPartBakedModel;
import net.minecraft.client.resources.model.SimpleBakedModel;
import net.minecraft.client.resources.model.WeightedBakedModel;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.RandomSource;
import net.minecraft.util.random.WeightedEntry;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.apache.commons.lang3.tuple.Pair;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class DressTest {
	private static BlockState leaves;

	@BeforeAll
	static void prepare() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		leaves = Blocks.OAK_LEAVES.defaultBlockState();
	}

	private static int count(BakedModel model, Direction side) {
		return model.getQuads(leaves, side, RandomSource.create(0)).size();
	}

	private final Dress bushy = new BushyLeaves(sprite -> Sprites.sprite("ragged"));

	@Test
	void leavesKeepTheirSidesAndGetTwigs() {
		var cube = Sprites.cube(Sprites.sprite("leaves"));
		var dressed = assertInstanceOf(WeightedBakedModel.class, bushy.on(leaves, cube, BushyLeaves.VARIANTS, true));
		assertEquals(BushyLeaves.VARIANTS, dressed.list.size());
		for (var look : dressed.list) {
			assertInstanceOf(SimpleBakedModel.class, look.data());
			assertEquals(4, count(look.data(), null));
			for (var side : Direction.values()) {
				assertSame(cube.getQuads(leaves, side, null).getFirst(), look.data().getQuads(leaves, side, null).getFirst());
			}
		}
		assertEquals(0, count(cube, null), "the model of the resource pack has to stay as it is");
	}

	/** Those that turn the block by chance keep their chances. */
	@Test
	void everyLookIsDressed() {
		var one = Sprites.cube(Sprites.sprite("leaves"));
		var other = Sprites.cube(Sprites.sprite("leaves"));
		var dressed = (WeightedBakedModel) bushy.on(leaves,
				new WeightedBakedModel(List.of(WeightedEntry.wrap(one, 1), WeightedEntry.wrap(other, 3))), 2, true);
		assertEquals(List.of(1, 1, 3, 3), dressed.list.stream().map(look -> look.weight().asInt()).toList());
	}

	@Test
	void whatHasTwigsAlreadyOrIsUnknownStays() {
		var sprite = Sprites.sprite("leaves");
		var own = Sprites.loose(sprite, Sprites.upright(sprite, 1));
		assertSame(own, bushy.on(leaves, own, BushyLeaves.VARIANTS, true));
		var cube = Sprites.cube(sprite);
		assertSame(cube, new BushyLeaves(leaves -> null).on(leaves, cube, BushyLeaves.VARIANTS, true));
		var foreign = new WeightedBakedModel(List.of(WeightedEntry.wrap(cube, 1))) {};
		assertSame(foreign, bushy.on(leaves, foreign, BushyLeaves.VARIANTS, true));
	}

	@Test
	void modelsOfSeveralPartsGetOneMore() {
		var sprite = Sprites.sprite("dust");
		var parts = new MultiPartBakedModel(
				List.of(Pair.of(state -> false, Sprites.cube(sprite)), Pair.of(state -> true, Sprites.cube(sprite))));
		var more = (MultiPartBakedModel) Dress.add(leaves, parts, quads -> quads.at(null).add(Sprites.upright(sprite, 1)));
		assertEquals(3, more.selectors.size());
		assertEquals(1, count(more, null));
		assertEquals(1, count(more, Direction.UP));
	}

	@Test
	void cropsStandOnTheirFieldAndPetalsAboveTheGround() {
		var sprite = Sprites.sprite("wheat");
		var field = Sprites.loose(sprite, Sprites.upright(sprite, 1), Sprites.upright(sprite, 1));
		Dress crops = FullPlants::crops;
		var dressed = (WeightedBakedModel) crops.on(leaves, field, FullPlants.VARIANTS, false);
		for (var look : dressed.list) {
			for (var quad : look.data().getQuads(leaves, null, null)) {
				assertEquals(-1 / 16F, Cards.lowest(quad), 1e-6);
				assertTrue(Cards.highest(quad) < 1.3F);
			}
		}
		var petals = Cards.moved(Sprites.upright(sprite, 1), corner -> corner.set(corner.x / 2, 2 / 16F, corner.y / 2));
		Dress layers = FullPlants::petals;
		var full = (WeightedBakedModel) layers.on(leaves, Sprites.loose(sprite, petals), FullPlants.VARIANTS, false);
		for (var look : full.list) {
			assertEquals(3, count(look.data(), null));
			assertTrue(look.data().getQuads(leaves, null, null).stream().allMatch(quad -> Cards.lowest(quad) > 0));
		}
	}

	/** Plants of other mods may consist of parts, and show none of them before they have grown. */
	@Test
	void whatIsNotToBeSeenHasNoRoots() {
		var sprite = Sprites.sprite("wheat");
		var seed = new MultiPartBakedModel(List.of(Pair.of(state -> false, Sprites.loose(sprite, Sprites.upright(sprite, 1)))));
		Dress crops = FullPlants::crops;
		assertFalse(BlockLooks.endsWithRoots(leaves, crops.on(leaves, seed, FullPlants.VARIANTS, false)));
	}

	/** Some have two blocks for wheat, or rows that lean over. One block of straight ones would be less than that. */
	@Test
	void whatAPackHasSpreadOutStaysAsItIs() {
		var sprite = Sprites.sprite("wheat");
		Dress crops = FullPlants::crops;
		var straight = Sprites.upright(sprite, 1);
		var tall = Sprites.loose(sprite, Sprites.upright(sprite, 2), Sprites.upright(sprite, 2));
		assertSame(tall, crops.on(leaves, tall, FullPlants.VARIANTS, false));
		var leaning = Sprites.loose(sprite, straight, Cards.moved(straight, corner -> corner.add(0, 0, 0.4F * corner.y)));
		assertSame(leaning, crops.on(leaves, leaning, FullPlants.VARIANTS, false));
	}

	@Test
	void hairIsAboveTheWoolOnEverySide() {
		var wool = Sprites.cube(Sprites.sprite("wool"));
		var hairy = new Fur(sprite -> Sprites.sprite("hair")).on(leaves, wool, 1, true);
		for (var side : Direction.values()) {
			assertEquals(3, count(hairy, side));
			var out = side.step();
			float before = -1;
			for (var quad : hairy.getQuads(leaves, side, null)) {
				float far = Cards.middle(quad).dot(out);
				assertTrue(before == -1 || far > before);
				before = far;
			}
		}
	}
}
