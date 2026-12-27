package de.raindancer118.damascium.helpers;

import com.mojang.blaze3d.vertex.VertexConsumer;
import de.raindancer118.damascium.Game;
import de.raindancer118.damascium.Settings;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.client.Minecraft;

/**
 * A dark red rim around the picture that beats like a heart when there is little health left. It is a ring of a few triangles, so the
 * middle of the picture is not even touched.
 */
public final class HeartRim {
	/** With so much health, two for each heart, it begins. */
	private static final float ENOUGH = 12;
	/** For players that never have that much. */
	private static final float ENOUGH_OF_ALL = 0.6F;
	private static final int COLOR = 0x5E0308;
	private static final float MOST_OPACITY = 0.72F;
	/** Between two beats this much is left. */
	private static final double CALM = 0.55;
	private static final double SLOWEST_BEAT = 60 / 60.0;
	private static final double FASTEST_BEAT = 100 / 60.0;
	/** After this time two thirds of the way to another strength are done. */
	private static final double SECONDS = 0.25;
	private static final double LONGEST_FRAME = 0.1;
	private static final double CLOSE = 0.002;

	/** Nothing is drawn closer to the middle, which is 0. The middle of each edge of the picture is 1. */
	static final double CLEAR = 0.6;
	/** How square the rim is: 2 would be round. */
	private static final double SQUARE = 2.6;
	private static final int SPOKES_PER_EDGE = 8;
	private static final int SPOKES = 4 * SPOKES_PER_EDGE;
	private static final int RINGS = 6;
	/** For each corner of the net its place from -1 to 1 in both directions, and how opaque it is. */
	private static final float[] NET = net();

	private static double strength;
	private static double beat;
	private static long last;

	private HeartRim() {}

	/** Below everything else of the interface. */
	public static void draw(GuiGraphicsExtractor graphics) {
		int wish = Settings.get().lowHealth;
		if (wish == 0) {
			return;
		}
		var game = Minecraft.getInstance();
		var player = game.player;
		long now = System.nanoTime();
		double seconds = game.isPaused() ? 0 : Math.min((now - last) / 1e9, LONGEST_FRAME);
		last = now;
		boolean isShown = player != null && game.gameMode != null && game.gameMode.canHurtPlayer() && player.isAlive();
		double danger = isShown ? danger(player.getHealth() + player.getAbsorptionAmount(), player.getMaxHealth()) : 0;
		double wanted = Math.pow(danger, 0.7);
		strength = wanted + (strength - wanted) * Math.exp(-seconds / SECONDS);
		if (strength < CLOSE) {
			beat = 0;
			return;
		}
		beat = (beat + seconds * (SLOWEST_BEAT + (FASTEST_BEAT - SLOWEST_BEAT) * danger)) % 1;
		if (!Game.isHudHidden(game)) {
			draw(graphics, MOST_OPACITY * wish / 100 * (float) (strength * (CALM + (1 - CALM) * beat(beat))));
		}
	}

	/** @return from 0 for enough to 1 for nothing at all */
	static double danger(float health, float mostHealth) {
		float enough = Math.min(ENOUGH, mostHealth * ENOUGH_OF_ALL);
		// Not the other way around: a server can send what is no number at all
		return health < enough ? Math.clamp(1 - health / enough, 0, 1) : 0;
	}

	/**
	 * A strong one and a weaker one right after it.
	 *
	 * @param moment from 0 to 1, where it begins again
	 */
	static double beat(double moment) {
		return Math.min(1, bump((moment - 0.25) / 0.1) + 0.6 * bump((moment - 0.52) / 0.13));
	}

	private static double bump(double x) {
		return Math.exp(-x * x);
	}

	private static float[] net() {
		var net = new float[SPOKES * (RINGS + 1) * 3];
		int at = 0;
		for (int spoke = 0; spoke < SPOKES; spoke++) {
			double along = 2.0 * (spoke % SPOKES_PER_EDGE) / SPOKES_PER_EDGE - 1;
			int edge = spoke / SPOKES_PER_EDGE;
			// Around the picture, beginning at the upper left corner
			double x = edge == 0 ? along : edge == 1 ? 1 : edge == 2 ? -along : -1;
			double y = edge == 0 ? -1 : edge == 1 ? along : edge == 2 ? 1 : -along;
			double end = distance(x, y);
			for (int ring = 0; ring <= RINGS; ring++) {
				double from = CLEAR + (end - CLEAR) * ring / RINGS;
				net[at++] = (float) (x * from / end);
				net[at++] = (float) (y * from / end);
				net[at++] = (float) opacity(from);
			}
		}
		return net;
	}

	/** @return how far something is from the middle, in a way in which the corners are farther away than the edges */
	static double distance(double x, double y) {
		return Math.pow(Math.pow(Math.abs(x), SQUARE) + Math.pow(Math.abs(y), SQUARE), 1 / SQUARE);
	}

	/** @return 0 in the whole middle, 1 in the corners */
	static double opacity(double distance) {
		double share = Math.clamp((distance - CLEAR) / (distance(1, 1) - CLEAR), 0, 1);
		return share * share * (3 - 2 * share);
	}

	private static void draw(GuiGraphicsExtractor graphics, float opacity) {
		var all = new ScreenRectangle(0, 0, graphics.guiWidth(), graphics.guiHeight());
		graphics.guiRenderState.addGuiElement(new Rim(all, graphics.scissorStack.peek(), opacity));
	}

	/** The net, spread over the whole picture. */
	private record Rim(ScreenRectangle bounds, ScreenRectangle scissorArea, float opacity) implements GuiElementRenderState {
		@Override
		public void buildVertices(VertexConsumer to) {
			float middleX = bounds.width() / 2F;
			float middleY = bounds.height() / 2F;
			int next = (RINGS + 1) * 3;
			for (int spoke = 0; spoke < SPOKES; spoke++) {
				int one = spoke * next;
				int other = (spoke + 1) % SPOKES * next;
				for (int ring = 0; ring < RINGS; ring++) {
					// Seen from the front, the corners have to go around against the clock
					for (int corner = 0; corner < 4; corner++) {
						int at = (corner == 0 || corner == 3 ? one : other) + (ring + (corner == 0 || corner == 1 ? 0 : 1)) * 3;
						to.addVertex(middleX + NET[at] * middleX, middleY + NET[at + 1] * middleY, 0)
								.setColor((int) (NET[at + 2] * opacity * 255) << 24 | COLOR);
					}
				}
			}
		}

		@Override
		public GuiPipeline pipeline() {
			return GuiPipeline.DEFAULT;
		}

		@Override
		public TextureSetup textureSetup() {
			return TextureSetup.noTexture();
		}
	}
}
