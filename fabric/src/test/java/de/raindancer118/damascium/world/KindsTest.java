package de.raindancer118.damascium.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.transformer.meta.MixinMerged;

class KindsTest {
	private static final int SHAPE = Kinds.HARD | Kinds.CUBE | Kinds.LARGE | Kinds.TALL;

	/** What Mixin leaves behind in a class when a mod lets players walk through walls. */
	private static class Asks {
		private void handler$phase(BlockGetter level, BlockPos pos, CollisionContext who, CallbackInfoReturnable<VoxelShape> cir) {
		}
	}

	private static class AsksNobody {
		private void handler$phase(CallbackInfoReturnable<VoxelShape> cir) {
		}
	}

	private static class Replaces {
		private VoxelShape modifyReturnValue$phase(VoxelShape own) {
			return own;
		}
	}

	private static class Harmless {
		private void handler$cache(CallbackInfo ci) {
		}

		private void handler$light(CallbackInfoReturnable<Boolean> cir) {
		}

		public VoxelShape getShape(BlockGetter level, BlockPos pos, CollisionContext who) {
			return null;
		}
	}

	/** Mixin's own mark cannot be written down in Java, only added to a finished class. */
	private static Class<?> merged(Class<?> type) throws IOException {
		var node = new ClassNode();
		try (var in = type.getResourceAsStream(type.getName().replaceAll(".*\\.", "") + ".class")) {
			new ClassReader(in).accept(node, 0);
		}
		for (var method : node.methods) {
			if (method.name.contains("$")) {
				var mark = method.visitAnnotation(Type.getDescriptor(MixinMerged.class), true);
				mark.visit("mixin", "other.StateMixin");
				mark.visit("priority", 1000);
			}
		}
		var writer = new ClassWriter(0);
		node.accept(writer);
		return new ClassLoader(type.getClassLoader()) {
			Class<?> define(byte[] code) {
				return defineClass(type.getName(), code, 0, code.length);
			}
		}.define(writer.toByteArray());
	}

	@Test
	void seesWhoElseDecidesAboutShapes() throws IOException {
		assertFalse(Kinds.isChanged(Asks.class));
		assertTrue(Kinds.isChanged(merged(Asks.class)));
		assertTrue(Kinds.isChanged(merged(AsksNobody.class)));
		assertTrue(Kinds.isChanged(merged(Replaces.class)));
		assertFalse(Kinds.isChanged(merged(Harmless.class)));
		assertFalse(Kinds.isChanged(BlockBehaviour.BlockStateBase.class));
		assertFalse(Kinds.isChanged(Block.class));
	}

	/** A shape another mod has a say in can be any shape, for air as well. */
	@Test
	void asksForEveryShapeThen() {
		for (var state : Chunks.ALL) {
			int asked = Kinds.find(state, true);
			assertEquals(state.hasLargeCollisionShape() ? Kinds.HARD | Kinds.LARGE : Kinds.HARD, asked & SHAPE, state.toString());
			assertEquals(Kinds.find(state, false) & ~SHAPE, asked & ~SHAPE, state.toString());
		}
	}
}
