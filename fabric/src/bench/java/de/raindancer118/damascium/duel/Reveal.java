package de.raindancer118.damascium.duel;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import java.io.IOException;
import java.nio.FloatBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.system.MemoryUtil;

/**
 * Keeps what was drawn for the player's eyes and moves the camera out of them, to show how little of the world that is.
 * {@code tools/duel.sh reveal damascium -Dduel.direct=false -Dduel.reveal=-90,70,-20,70,-10 -Dduel.steps=60}: how many blocks the
 * camera moves to the right, up and forward, how far ahead and above it looks in the end, and how many pictures the way takes.
 * Pictures are transparent where nothing was drawn. The last one shows the whole world from there.
 */
public final class Reveal {
	static final String WANTED = System.getProperty("duel.reveal");
	private static final int STEPS = Integer.getInteger("duel.steps", 1);
	private static final double FOCUS = 64;

	/** Nothing is chosen any more, whatever the camera sees. */
	public static boolean frozen;
	/** Terrain only, without sky and fog. */
	public static boolean bare;
	/** null while the player looks */
	public static Vec3 place;
	public static float yaw;
	public static float pitch;

	private static final Deque<Shot> SHOTS = new ArrayDeque<>();
	private static final List<String> PLACES = new ArrayList<>();
	private static Shot current;
	private static long waitUntil;
	private static Path folder;
	private static Vec3 eye;
	private static float eyeYaw;
	private static float eyePitch;
	private static FloatBuffer depth;

	/** @param way 0 in the player's eyes, 1 at the end */
	private record Shot(String name, double way, boolean frozen, boolean bare, double seconds) {
	}

	private Reveal() {
	}

	static void start(String name, Path out) {
		folder = out.resolve(name);
		var player = Minecraft.getInstance().player;
		eye = player.getEyePosition();
		eyeYaw = player.getYRot();
		eyePitch = player.getXRot();
		// It takes a second frame to know what is hidden
		SHOTS.add(new Shot("sky", 0, false, false, 0.5));
		SHOTS.add(new Shot("eyes", 0, true, true, 0));
		for (int i = 1; i <= STEPS; i++) {
			SHOTS.add(new Shot("way-%03d".formatted(i), i / (double) STEPS, true, true, 0));
		}
		SHOTS.add(new Shot("world", 1, false, true, 12));
	}

	/** @return whether there is more to come */
	static boolean afterFrame() {
		if (current != null) {
			if (current.seconds > 0 && System.nanoTime() < waitUntil) {
				return true;
			}
			shoot(current.name);
		}
		current = SHOTS.poll();
		if (current == null) {
			frozen = false;
			bare = false;
			place = null;
			MemoryUtil.memFree(depth);
			depth = null;
			write();
			return false;
		}
		waitUntil = System.nanoTime() + (long) (current.seconds * 1e9);
		frozen = current.frozen;
		bare = current.bare;
		move(current.way);
		return true;
	}

	private static void move(double way) {
		double[] wanted = Arrays.stream(WANTED.split(",")).mapToDouble(Double::parseDouble).toArray();
		var ahead = Vec3.directionFromRotation(0, eyeYaw);
		var right = new Vec3(-ahead.z, 0, ahead.x);
		double s = way * way * (3 - 2 * way);
		place = eye.add(right.scale(wanted[0] * s)).add(0, wanted[1] * s, 0).add(ahead.scale(wanted[2] * s));
		var from = eye.add(Vec3.directionFromRotation(eyePitch, eyeYaw).scale(FOCUS));
		var to = eye.add(ahead.scale(wanted[3])).add(0, wanted[4], 0);
		var line = from.lerp(to, s).subtract(place);
		yaw = (float) Math.toDegrees(Mth.atan2(-line.x, line.z));
		pitch = (float) -Math.toDegrees(Mth.atan2(line.y, line.horizontalDistance()));
	}

	/** Minecraft clears the depth before it draws the hand. */
	public static void afterWorld() {
		if (!bare) {
			return;
		}
		var target = Minecraft.getInstance().getMainRenderTarget();
		if (depth == null) {
			depth = MemoryUtil.memAllocFloat(target.width * target.height);
		}
		RenderSystem.bindTexture(target.getDepthTextureId());
		GL11C.glPixelStorei(GL11C.GL_PACK_ALIGNMENT, 4);
		GL11C.glGetTexImage(GL11C.GL_TEXTURE_2D, 0, GL11C.GL_DEPTH_COMPONENT, GL11C.GL_FLOAT, depth);
	}

	private static void shoot(String name) {
		var target = Minecraft.getInstance().getMainRenderTarget();
		int width = target.width;
		int height = target.height;
		try (var image = new NativeImage(width, height, false)) {
			RenderSystem.bindTexture(target.getColorTextureId());
			image.downloadTexture(0, false);
			for (int y = 0; y < height; y++) {
				for (int x = 0; x < width; x++) {
					boolean drawn = !bare || depth.get(y * width + x) < 1;
					image.setPixelRGBA(x, y, drawn ? image.getPixelRGBA(x, y) | 0xFF000000 : 0);
				}
			}
			image.flipY();
			Files.createDirectories(folder);
			image.writeToFile(folder.resolve(name + ".png"));
		} catch (IOException failure) {
			throw new IllegalStateException(failure);
		}
		PLACES.add(String.format(Locale.ROOT, "%s %.4f %.4f %.4f %.4f %.4f", name, place.x, place.y, place.z, yaw, pitch));
	}

	private static void write() {
		try {
			PLACES.add("fov " + Minecraft.getInstance().options.fov().get());
			Files.write(folder.resolve("places.txt"), PLACES);
			PLACES.clear();
		} catch (IOException failure) {
			throw new IllegalStateException(failure);
		}
	}
}
