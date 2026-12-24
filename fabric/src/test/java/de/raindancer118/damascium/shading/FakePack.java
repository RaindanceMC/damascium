package de.raindancer118.damascium.shading;

import java.lang.reflect.Field;
import sun.misc.Unsafe;

/** Lets everything believe that a pack draws. A real one needs a graphics card. */
public final class FakePack implements AutoCloseable {
	private static final Field PIPELINE = Reach.field(Frame.class, "pipeline");

	public FakePack() {
		try {
			PIPELINE.set(null, ((Unsafe) Reach.field(Unsafe.class, "theUnsafe").get(null)).allocateInstance(Pipeline.class));
		} catch (ReflectiveOperationException broken) {
			throw new AssertionError(broken);
		}
	}

	/** What is drawn next belongs to this. */
	public void draws(int entity, int blockEntity) {
		VertexMarks.entity(entity);
		VertexMarks.blockEntity(blockEntity);
	}

	@Override
	public void close() {
		VertexMarks.forget();
		try {
			PIPELINE.set(null, null);
		} catch (IllegalAccessException broken) {
			throw new AssertionError(broken);
		}
	}
}
