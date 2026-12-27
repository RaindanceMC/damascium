package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.vertex.QuadInstance;
import de.raindancer118.damascium.platform.Additions;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.block.dispatch.SingleVariant;
import net.minecraft.client.resources.model.SimpleModelWrapper;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.geometry.QuadCollection;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.client.model.quad.BakedColors;
import net.neoforged.neoforge.client.model.quad.BakedNormals;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Models of other mods may bring colours and directions for each corner. */
class BakedColorsTest {
	private static BlockModels models;

	@BeforeAll
	static void load() throws Exception {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		models = Looks.load(true);
	}

	private static SimpleModelWrapper stone() {
		var parts = new ArrayList<BlockStateModelPart>();
		models.model(Blocks.COBBLESTONE.defaultBlockState()).collectParts(RandomSource.create(1), parts);
		return (SimpleModelWrapper) parts.getFirst();
	}

	private static BakedQuad with(BakedQuad quad, BakedNormals normals, BakedColors colors) {
		return new BakedQuad(quad.position0(), quad.position1(), quad.position2(), quad.position3(), quad.packedUV0(), quad.packedUV1(),
				quad.packedUV2(), quad.packedUV3(), quad.direction(), quad.materialInfo(), normals, colors);
	}

	private static BlockStateModel model(BakedQuad quad) {
		var like = stone();
		var quads = new QuadCollection.Builder().addUnculledFace(quad).build();
		BlockStateModelPart part = new SimpleModelWrapper(quads, like.useAmbientOcclusion(), like.particleMaterial());
		return new SingleVariant(part);
	}

	@Test
	void drawThemselves() {
		var state = Blocks.COBBLESTONE.defaultBlockState();
		var quad = stone().getQuads(Direction.UP).getFirst();
		assertFalse(Additions.drawsItself(state, model(quad)));
		assertTrue(Additions.drawsItself(state, model(with(quad, BakedNormals.UNSPECIFIED, BakedColors.of(0xFF00FF00)))));
		assertTrue(Additions.drawsItself(state, model(with(quad, BakedNormals.of(BakedNormals.pack(1, 0, 0)), BakedColors.DEFAULT))));
	}

	@Test
	void everyCornerHasItsOwn() {
		var quad = with(stone().getQuads(Direction.UP).getFirst(), BakedNormals.UNSPECIFIED,
				BakedColors.of(0xFFFF0000, 0xFF00FF00, 0xFF0000FF, 0xFFFFFFFF));
		var seen = new int[4];
		var sink = new MeshSink() {
			@Override
			void quad(PackedQuad baked, int layer, int x, int y, int z, int[] colors, int[] light) {
				System.arraycopy(colors, 0, seen, 0, 4);
			}
		};
		new BlockOutput(sink).put(1, 2, 3, quad, new QuadInstance());
		assertEquals(List.of(0xFF0000FF, 0xFF00FF00, 0xFFFF0000, 0xFFFFFFFF), Arrays.stream(seen).boxed().toList());
	}
}
