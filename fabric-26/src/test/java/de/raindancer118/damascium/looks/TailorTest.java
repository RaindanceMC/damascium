package de.raindancer118.damascium.looks;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.block.dispatch.WeightedVariants;
import net.minecraft.client.renderer.block.dispatch.multipart.MultiPartModel;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.RandomSource;
import net.minecraft.util.random.Weighted;
import net.minecraft.util.random.WeightedList;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class TailorTest {
	private static BlockState leaves;

	@BeforeAll
	static void prepare() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		leaves = Blocks.OAK_LEAVES.defaultBlockState();
	}

	private static List<BakedQuad> quads(BlockStateModel model, Direction side) {
		var parts = new ArrayList<BlockStateModelPart>();
		model.collectParts(RandomSource.create(0), parts);
		return parts.stream().flatMap(part -> part.getQuads(side).stream()).toList();
	}

	private static List<Weighted<BlockStateModel>> looks(BlockStateModel model) {
		return assertInstanceOf(WeightedVariants.class, model).list.unwrap();
	}

	@SafeVarargs
	private static BlockStateModel choice(Weighted<BlockStateModel>... looks) {
		return new WeightedVariants(WeightedList.of(looks));
	}

	private final Tailor bushy = Tailor.changing(new BushyLeaves(sprite -> Sprites.sprite("ragged")), BushyLeaves.VARIANTS);

	@Test
	void leavesKeepTheirSidesAndGetTwigs() {
		var cube = Sprites.cube(Sprites.sprite("leaves"));
		var dressed = looks(bushy.dress(leaves, cube));
		assertEquals(BushyLeaves.VARIANTS, dressed.size());
		for (var look : dressed) {
			assertEquals(4, quads(look.value(), null).size());
			for (var side : Direction.values()) {
				assertSame(quads(cube, side).getFirst(), quads(look.value(), side).getFirst());
			}
		}
		assertTrue(quads(cube, null).isEmpty(), "the model of the resource pack has to stay as it is");
		assertSame(bushy.dress(leaves, cube), bushy.dress(leaves, cube));
	}

	/** Those that turn the block by chance keep their chances. */
	@Test
	void everyLookIsDressed() {
		var one = Sprites.cube(Sprites.sprite("leaves"));
		var other = Sprites.cube(Sprites.sprite("leaves"));
		var dressed = Tailor.changing(new BushyLeaves(sprite -> Sprites.sprite("ragged")), 2)
				.dress(leaves, choice(new Weighted<>(one, 1), new Weighted<>(other, 3)));
		assertEquals(List.of(1, 1, 3, 3), looks(dressed).stream().map(Weighted::weight).toList());
	}

	@Test
	void whatHasTwigsAlreadyOrIsUnknownStays() {
		var sprite = Sprites.sprite("leaves");
		var own = Sprites.loose(sprite, Sprites.upright(sprite, 1));
		assertSame(own, bushy.dress(leaves, own));
		var cube = Sprites.cube(sprite);
		assertSame(cube, Tailor.changing(new BushyLeaves(leaves -> null), BushyLeaves.VARIANTS).dress(leaves, cube));
		var foreign = new WeightedVariants(WeightedList.of(List.of(new Weighted<>(cube, 1)))) {};
		assertSame(foreign, bushy.dress(leaves, foreign));
	}

	private static MultiPartModel fence(BlockState state, BlockStateModel hidden, BlockStateModel shown) {
		return new MultiPartModel(new MultiPartModel.SharedBakedState(
				List.of(new MultiPartModel.Selector<>(any -> false, hidden), new MultiPartModel.Selector<>(any -> true, shown))), state);
	}

	@Test
	void modelsOfSeveralPartsGetOneMore() {
		var sprite = Sprites.sprite("dust");
		var parts = fence(leaves, Sprites.cube(sprite), Sprites.cube(sprite));
		var adding = Tailor.adding((quads, variant) -> quads.at(null).add(Sprites.upright(sprite, 1)));
		var more = (MultiPartModel) adding.dress(leaves, parts);
		assertEquals(3, more.shared.selectors.size());
		assertEquals(1, quads(more, null).size());
		assertEquals(1, quads(more, Direction.UP).size());
		var next = (MultiPartModel) adding.dress(leaves, new MultiPartModel(parts.shared, leaves));
		assertSame(more.shared, next.shared, "states share their parts");
	}

	@Test
	void everyPartIsChanged() {
		var sprite = Sprites.sprite("fire");
		var flames = Sprites.loose(sprite, Sprites.upright(sprite, 1.4F));
		var low = Tailor.changing((quads, variant) -> {
			quads.at(null).replaceAll(flame -> Cards.moved(flame, corner -> corner.mul(1, 0.5F, 1)));
			return true;
		}, 1).dress(leaves, fence(leaves, flames, flames));
		assertEquals(0.7F, Cards.highest(quads(low, null).getFirst()), 1e-6);
	}

	@Test
	void cropsStandOnTheirFieldAndPetalsAboveTheGround() {
		var sprite = Sprites.sprite("wheat");
		var field = Sprites.loose(sprite, Sprites.upright(sprite, 1), Sprites.upright(sprite, 1));
		for (var look : looks(Tailor.changing(FullPlants::crops, FullPlants.VARIANTS).dress(leaves, field))) {
			for (var quad : quads(look.value(), null)) {
				assertEquals(-1 / 16F, Cards.lowest(quad), 1e-6);
				assertTrue(Cards.highest(quad) < 1.3F);
			}
		}
		var petals = Cards.moved(Sprites.upright(sprite, 1), corner -> corner.set(corner.x / 2, 2 / 16F, corner.y / 2));
		for (var look : looks(Tailor.changing(FullPlants::petals, FullPlants.VARIANTS).dress(leaves, Sprites.loose(sprite, petals)))) {
			var layers = quads(look.value(), null);
			assertEquals(3, layers.size());
			assertTrue(layers.stream().allMatch(quad -> Cards.lowest(quad) > 0));
		}
	}

	@Test
	void hairIsAboveTheWoolOnEverySide() {
		var wool = Sprites.cube(Sprites.sprite("wool"));
		var hairy = Tailor.changing(new Fur(sprite -> Sprites.sprite("hair")), 1).dress(leaves, wool);
		for (var side : Direction.values()) {
			assertEquals(3, quads(hairy, side).size());
			var out = new Vector3f(side.step());
			float before = -1;
			for (var quad : quads(hairy, side)) {
				float far = Cards.middle(quad).dot(out);
				assertTrue(before == -1 || far > before);
				before = far;
			}
		}
	}
}
