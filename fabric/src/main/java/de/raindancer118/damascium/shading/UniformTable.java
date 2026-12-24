package de.raindancer118.damascium.shading;

import java.util.HashMap;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.DoubleSupplier;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** All uniforms by their names, with a way to add one for each kind of value. Those that change per draw are asked for in every draw. */
final class UniformTable {
	final Map<String, UniformValue> values = new HashMap<>();

	void floats(String name, int size, UniformValue.Floats fill) {
		values.put(name, UniformValue.floats(size, false, fill));
	}

	void floatsPerDraw(String name, int size, UniformValue.Floats fill) {
		values.put(name, UniformValue.floats(size, true, fill));
	}

	void ints(String name, int size, UniformValue.Ints fill) {
		values.put(name, UniformValue.ints(size, false, fill));
	}

	void intsPerDraw(String name, int size, UniformValue.Ints fill) {
		values.put(name, UniformValue.ints(size, true, fill));
	}

	/** Shaders get it as a float. */
	void number(String name, DoubleSupplier value) {
		floats(name, 1, to -> to[0] = (float) value.getAsDouble());
	}

	void integer(String name, IntSupplier value) {
		ints(name, 1, to -> to[0] = value.getAsInt());
	}

	void integerPerDraw(String name, IntSupplier value) {
		intsPerDraw(name, 1, to -> to[0] = value.getAsInt());
	}

	void flag(String name, BooleanSupplier value) {
		integer(name, () -> value.getAsBoolean() ? 1 : 0);
	}

	void matrix(String name, Supplier<Matrix4f> value) {
		floats(name, 16, to -> value.get().get(to));
	}

	/** @param value the matrix that shaders get the inverse of */
	void inverse(String name, Supplier<Matrix4f> value) {
		var inverse = new Matrix4f();
		floats(name, 16, to -> value.get().invert(inverse.identity()).get(to));
	}

	void matrixPerDraw(String name, Supplier<Matrix4f> value) {
		floatsPerDraw(name, 16, to -> value.get().get(to));
	}

	void vector(String name, Supplier<Vec3> value) {
		floats(name, 3, to -> {
			var vector = value.get();
			to[0] = (float) vector.x;
			to[1] = (float) vector.y;
			to[2] = (float) vector.z;
		});
	}

	void direction(String name, Supplier<Vector3f> value) {
		floats(name, 3, to -> {
			var direction = value.get();
			to[0] = direction.x;
			to[1] = direction.y;
			to[2] = direction.z;
		});
	}
}
