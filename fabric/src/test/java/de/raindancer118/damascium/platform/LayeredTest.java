package de.raindancer118.damascium.platform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.mojang.blaze3d.vertex.VertexConsumer;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.renderer.v1.material.BlendMode;
import net.fabricmc.fabric.api.renderer.v1.material.RenderMaterial;
import net.fabricmc.fabric.api.renderer.v1.mesh.QuadEmitter;
import net.fabricmc.fabric.api.renderer.v1.model.ForwardingBakedModel;
import net.fabricmc.fabric.api.renderer.v1.render.RenderContext;
import net.minecraft.SharedConstants;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class LayeredTest {
	/** Quads of a model that arrived, by the layer that was open then. Null is the block's usual one. */
	private final List<RenderType> arrived = new ArrayList<>();
	private final ArrayDeque<RenderContext.QuadTransform> transforms = new ArrayDeque<>();
	private final Function<RenderType, VertexConsumer> layers = type -> {
		open = type;
		return null;
	};
	private RenderType open;
	private BlendMode wanted;

	@BeforeAll
	static void start() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	/** A renderer that knows as much about layers as the one of the Fabric API does outside of Minecraft's own chunks: nothing. */
	private RenderContext renderer() {
		var material = fake(RenderMaterial.class, (self, method, arguments) -> method.getName().equals("blendMode") ? wanted : null);
		var emitter = fake(QuadEmitter.class, (self, method, arguments) -> {
			if (method.getName().equals("material")) {
				return material;
			}
			if (transforms.stream().allMatch(transform -> transform.transform((QuadEmitter) self))) {
				arrived.add(open);
			}
			return self;
		});
		return fake(RenderContext.class, (self, method, arguments) -> {
			switch (method.getName()) {
				case "pushTransform" -> transforms.push((RenderContext.QuadTransform) arguments[0]);
				case "popTransform" -> transforms.pop();
				default -> {
				}
			}
			return method.getName().equals("getEmitter") ? emitter : null;
		});
	}

	private static <T> T fake(Class<T> type, InvocationHandler answers) {
		return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, answers));
	}

	private class Model extends ForwardingBakedModel {
		private final BlendMode[] quads;

		Model(BlendMode... quads) {
			this.quads = quads;
		}

		@Override
		public void emitBlockQuads(BlockAndTintGetter level, BlockState state, BlockPos pos, Supplier<RandomSource> random,
				RenderContext context) {
			for (var quad : quads) {
				if (quad == null) {
					throw new IllegalStateException("Broken model");
				}
				wanted = quad;
				context.getEmitter().emit();
			}
		}
	}

	@Test
	void everyQuadArrivesOnceInItsLayer() {
		var model = new Model(BlendMode.DEFAULT, BlendMode.CUTOUT, BlendMode.DEFAULT, BlendMode.TRANSLUCENT, BlendMode.SOLID,
				BlendMode.CUTOUT_MIPPED);
		new Layered(model, layers).emitBlockQuads(null, null, BlockPos.ZERO, RandomSource::create, renderer());
		assertEquals(
				Arrays.asList(null, RenderType.cutout(), null, RenderType.translucent(), RenderType.solid(), RenderType.cutoutMipped()),
				arrived);
	}

	/** What a model changes about its quads itself comes first, only then it is clear which layer they want. */
	@Test
	void theLastWordCounts() {
		var model = new Model(BlendMode.DEFAULT) {
			@Override
			public void emitBlockQuads(BlockAndTintGetter level, BlockState state, BlockPos pos, Supplier<RandomSource> random,
					RenderContext context) {
				context.pushTransform(quad -> {
					wanted = BlendMode.CUTOUT;
					return true;
				});
				super.emitBlockQuads(level, state, pos, random, context);
				context.popTransform();
			}
		};
		new Layered(model, layers).emitBlockQuads(null, null, BlockPos.ZERO, RandomSource::create, renderer());
		assertEquals(List.of(RenderType.cutout()), arrived);
	}

	/** The renderer uses the same context for all blocks. */
	@Test
	void aBrokenModelLeavesNothingBehind() {
		var broken = new Layered(new Model(BlendMode.CUTOUT, null), layers);
		var renderer = renderer();
		assertThrows(IllegalStateException.class, () -> broken.emitBlockQuads(null, null, BlockPos.ZERO, RandomSource::create, renderer));
		assertEquals(0, transforms.size());
	}

	@Test
	void theRendererStillAsksTheModel() {
		var model = new Model() {
			@Override
			public boolean isVanillaAdapter() {
				return false;
			}

			@Override
			public boolean useAmbientOcclusion() {
				return false;
			}
		};
		assertFalse(new Layered(model, layers).isVanillaAdapter());
		assertFalse(new Layered(model, layers).useAmbientOcclusion());
	}
}
