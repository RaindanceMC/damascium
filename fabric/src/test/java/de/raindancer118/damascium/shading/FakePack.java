package de.raindancer118.damascium.shading;

import java.lang.reflect.Field;
import sun.misc.Unsafe;

/** Lets everything believe that a pack draws. A real one needs a graphics card. */
public final class FakePack implements AutoCloseable {
	private static final Field PIPELINE = open(Frame.class, "pipeline");

	public FakePack() {
		try {
			PIPELINE.set(null, ((Unsafe) open(Unsafe.class, "theUnsafe").get(null)).allocateInstance(Pipeline.class));
		} catch (ReflectiveOperationException broken) {
			throw new AssertionError(broken);
		}
	}

	private static Field open(Class<?> owner, String name) {
		try {
			var field = owner.getDeclaredField(name);
			field.setAccessible(true);
			return field;
		} catch (NoSuchFieldException broken) {
			throw new AssertionError(broken);
		}
	}

	/** What is drawn next belongs to this. */
	public void draws(int entity, int blockEntity) {
		Marks.entity(entity);
		Marks.blockEntity(blockEntity);
	}

	@Override
	public void close() {
		Marks.forget();
		try {
			PIPELINE.set(null, null);
		} catch (IllegalAccessException broken) {
			throw new AssertionError(broken);
		}
	}
}
