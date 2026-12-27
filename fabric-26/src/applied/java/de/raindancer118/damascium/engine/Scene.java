package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.fail;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import de.raindancer118.damascium.Game;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import java.util.function.Supplier;
import java.util.stream.IntStream;
import javax.imageio.ImageIO;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/** Four sections above each other, seen from somewhere around them, and how Minecraft draws them. */
final class Scene implements AutoCloseable {
	static final int NOW = 100_000;
	static final int FADE = 1000;
	/** How far a colour may be off, of 255. */
	private static final int SAME = 3;
	/** How far our corners can be from Minecraft's, in blocks. */
	private static final double GRID = 1.0 / 4096;
	/** In what part of the pixels something else than Minecraft's may be in the same place. */
	private static final double MOST_ROUNDED = 0.01;
	/** After so many ways to round depth Minecraft has shown nearly every face that lies in one plane with others. */
	private static final int ROUNDINGS = 24;
	/** In how many pixels two faces may meet exactly. */
	static final int MOST_EQUAL = 4;
	/**
	 * A depth that is not reversed has steps of 3 mm at 50 blocks with Minecraft's 0.05, and faces closer than that would swap by rounding.
	 */
	private static final float NEAR = Game.NEAR_IS_LARGE ? 0.05F : 1;
	private static final float FAR = 1024;
	private static final int EMPTY = 0xFFFF00FF;

	final Place place;
	private final BlockModels models;
	final Vec3 camera;
	/** When each section appeared. */
	final int[] since;
	final List<Integer> farFirst;
	final Matrix4f view;
	final Matrix4f projection = perspective(NEAR, FAR);
	private final List<GpuBuffer> buffers = new ArrayList<>();

	Scene(BlockModels models, Random random, Place place, double distance) {
		this(models, random, place, distance, direction(random));
	}

	private Scene(BlockModels models, Random random, Place place, double distance, Vec3 direction) {
		this(models, random, place, center(place).add(direction.scale(distance)),
				new Matrix4f().lookAt(0, 0, 0, (float) -direction.x, (float) -direction.y, (float) -direction.z, 0, 1, 0));
	}

	private Scene(BlockModels models, Random random, Place place, Vec3 camera, Matrix4f view) {
		this.models = models;
		this.place = place;
		this.camera = camera;
		this.view = view;
		since = IntStream.range(0, Place.SECTIONS).map(i -> NOW - random.nextInt(2 * FADE)).toArray();
		farFirst = IntStream.range(0, Place.SECTIONS).boxed().sorted(Comparator.comparingDouble(i -> -center(i).distanceToSqr(camera)))
				.toList();
	}

	private static Matrix4f perspective(float near, float far) {
		return new Matrix4f().setPerspective((float) Math.toRadians(70), 1, Game.NEAR_IS_LARGE ? far : near,
				Game.NEAR_IS_LARGE ? near : far,
				Game.NEAR_IS_LARGE);
	}

	private static Vec3 center(Place place) {
		return new Vec3((place.x << 4) + 8, (Place.LOWEST << 4) + 8 * Place.SECTIONS, (place.z << 4) + 8);
	}

	private static Vec3 direction(Random random) {
		return new Vec3(random.nextGaussian(), random.nextGaussian(), random.nextGaussian()).normalize();
	}

	/**
	 * The same place from beside, but not looking past it.
	 * @param distance in blocks.
	 * @param angle in radians
	 */
	Scene moved(Random random, double distance, double angle) {
		while (true) {
			var axis = direction(random);
			var next = new Scene(models, random, place, camera.add(direction(random).scale(distance)),
					new Matrix4f().rotate((float) angle, (float) axis.x, (float) axis.y, (float) axis.z).mul(view));
			var middle = projection.mul(next.view, new Matrix4f())
					.transform(new Vector4f(center(place).subtract(next.camera).toVector3f(), 1));
			if (Math.max(Math.abs(middle.x), Math.abs(middle.y)) < 0.7 * middle.w) {
				return next;
			}
		}
	}

	private Vec3 center(int i) {
		return new Vec3((place.x << 4) + 8, (Place.LOWEST + i << 4) + 8, (place.z << 4) + 8);
	}

	Vec3 inSection(int i) {
		return camera.subtract(place.x << 4, Place.LOWEST + i << 4, place.z << 4);
	}

	Object minecrafts() {
		return Passes.terrain(this, models, buffers);
	}

	@Override
	public void close() {
		buffers.forEach(GpuBuffer::close);
		RenderSystem.getDynamicUniforms().reset();
	}

	/**
	 * Our corners lie on a grid, so where the noise of the textures jumps a few pixels get their neighbour's colour. A face that is
	 * missing, too much or drawn in the wrong order makes a whole spot of them.
	 *
	 * @param overlapping whether there are blocks with two faces in one plane, like walls or the lines of redstone. Rounding decides which
	 * of them is in front, also for Minecraft, and only the noise tells them apart
	 */
	void compare(Canvas canvas, Supplier<Terrain> terrain, Canvas.Mode mode, boolean overlapping, String what) {
		canvas.look(projection, camera);
		var theirs = canvas.draw(minecrafts(), mode);
		var ours = canvas.draw(terrain.get(), mode);
		int size = Canvas.SIZE;
		var different = new BitSet(size * size);
		var inPlace = new BitSet(size * size);
		for (int i = 0; i < size * size; i++) {
			if (differs(theirs.colors()[i], ours.colors()[i], mode)) {
				if (overlapping && Math.abs(distance(theirs.depths()[i]) - distance(ours.depths()[i])) < GRID) {
					inPlace.set(i);
				} else {
					different.set(i);
				}
			}
		}
		long spots = different.stream()
				.filter(i -> i % size + 1 < size && different.get(i + 1) && different.get(i + size) && different.get(i + size + 1)).count();
		long filled = filled(theirs);
		int either = inPlace.cardinality();
		dropMinecrafts(inPlace, canvas, ours, mode, filled * MOST_ROUNDED);
		if (filled < size * size / 30 || different.cardinality() > filled / 500 || spots > 0
				|| inPlace.cardinality() > filled * MOST_ROUNDED) {
			save(what, theirs, ours);
			fail(what + ": " + different.cardinality() + " of " + filled + " pixels differ, " + spots + " spots, " + either
					+ " times another colour in the same place, " + inPlace.cardinality() + " of them never Minecraft's");
		}
	}

	/**
	 * Forgets the pixels where Minecraft shows the very colour of ours once depth is rounded in another way. That only happens where
	 * several faces lie in one plane, or where such faces shine through something in front of them.
	 *
	 * @param enough with so few pixels left there is no need to go on
	 */
	private void dropMinecrafts(BitSet pixels, Canvas canvas, Canvas.Picture ours, Canvas.Mode mode, double enough) {
		for (int i = 1; i <= ROUNDINGS && pixels.cardinality() > enough; i++) {
			// Everything stays where it is on the screen
			canvas.look(perspective(NEAR * (1 + 0.013F * i), FAR + 37 * i), camera);
			var theirs = canvas.draw(minecrafts(), mode);
			for (int pixel = pixels.nextSetBit(0); pixel >= 0; pixel = pixels.nextSetBit(pixel + 1)) {
				if (!differs(theirs.colors()[pixel], ours.colors()[pixel], mode)) {
					pixels.clear(pixel);
				}
			}
		}
		canvas.look(projection, camera);
	}

	/** Where two faces have the very same depth the order decides, and that is up to us. See docs/PROOF.md. */
	static void compareExactly(Canvas.Picture expected, Canvas.Picture actual, String what) {
		long colors = IntStream.range(0, expected.colors().length).filter(i -> expected.colors()[i] != actual.colors()[i]).count();
		long depths = IntStream.range(0, expected.depths().length).filter(i -> expected.depths()[i] != actual.depths()[i]).count();
		long filled = filled(expected);
		if (filled < expected.colors().length / 20 || depths > 0 || colors > MOST_EQUAL) {
			save(what, expected, actual);
			fail(what + ": " + colors + " colours and " + depths + " depths of " + filled + " pixels differ");
		}
	}

	private static long filled(Canvas.Picture picture) {
		return Arrays.stream(picture.colors()).filter(color -> color != EMPTY).count();
	}

	/** In blocks along the view. */
	private static double distance(int depth) {
		float written = Float.intBitsToFloat(depth);
		return FAR * NEAR / ((Game.NEAR_IS_LARGE ? written : 1 - written) * (FAR - NEAR) + NEAR);
	}

	private static boolean differs(int theirs, int ours, Canvas.Mode mode) {
		if (mode.wireframe()) {
			// Lines run along the edge of the texture, where either side is as good
			return theirs == EMPTY != (ours == EMPTY);
		}
		for (int shift = 0; shift < 24; shift += 8) {
			if (Math.abs((ours >>> shift & 0xFF) - (theirs >>> shift & 0xFF)) > SAME) {
				return true;
			}
		}
		return false;
	}

	private static void save(String what, Canvas.Picture theirs, Canvas.Picture ours) {
		save(what + " theirs", theirs.colors());
		save(what + " ours", ours.colors());
	}

	private static void save(String name, int[] picture) {
		var image = new BufferedImage(Canvas.SIZE, Canvas.SIZE, BufferedImage.TYPE_INT_ARGB);
		for (int i = 0; i < picture.length; i++) {
			int color = picture[i];
			image.setRGB(i % Canvas.SIZE, i / Canvas.SIZE, color & 0xFF000000 | (color & 0xFF) << 16 | color & 0xFF00 | color >> 16 & 0xFF);
		}
		try {
			ImageIO.write(image, "png", new File(name.replaceAll("[^A-Za-z0-9]+", "-") + ".png"));
		} catch (IOException failure) {
			throw new UncheckedIOException(failure);
		}
	}
}
