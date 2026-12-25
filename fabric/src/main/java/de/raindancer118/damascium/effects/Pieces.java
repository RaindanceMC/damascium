package de.raindancer118.damascium.effects;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import de.raindancer118.damascium.Settings;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL13C;

/** Broken blocks burst into little cubes of their texture, and mobs into cubes of their colors. They bounce, lie still and get smaller. */
public final class Pieces {
	/** Along each edge of a whole block. */
	private static final int ALONG = 3;
	/** Of the texture, that one side of a piece shows. */
	private static final int PIXELS = 4;
	private static final int REST = 24;
	private static final int SHRINK = 10;
	private static final int LARGEST_TEXTURE = 1024 * 1024;
	private static final int[] UNKNOWN = {0xD8D8D8};

	private static final Map<ResourceLocation, int[]> COLORS = new HashMap<>();

	/** Bounces off the ground and walls, and lies flat in the end. */
	private static final Mote PIECE = (swarm, i) -> {
		int left = swarm.life[i] - swarm.age[i];
		float size = swarm.a[i] * Math.min(1, (float) left / SHRINK);
		swarm.width[i] = swarm.height[i] = size;
		swarm.alpha[i] = 1;
		if (swarm.state[i] == 1) {
			// Sinks with its middle while it gets smaller, so it stays on the ground
			swarm.y[i] -= swarm.oldHeight[i] - size;
			return left > 0;
		}
		Ground.look(swarm, i);
		boolean isWet = swarm.medium[i] == Ground.WATER;
		swarm.speedY[i] = swarm.speedY[i] * (isWet ? 0.8F : 0.98F) - (isWet ? 0.008F : 0.045F);
		if (isWet) {
			swarm.speedX[i] *= 0.85F;
			swarm.speedZ[i] *= 0.85F;
		}
		swarm.yaw[i] += swarm.b[i];
		swarm.pitch[i] += swarm.b[i] * 0.8F;
		bounce(swarm, i, size);
		return true;
	};

	private Pieces() {}

	private static void bounce(Swarm swarm, int i, float size) {
		double x = swarm.x[i];
		double y = swarm.y[i];
		double z = swarm.z[i];
		if (Ground.isBlocked(x + swarm.speedX[i] + Math.copySign(size, swarm.speedX[i]), y, z)) {
			swarm.speedX[i] *= -0.4F;
		}
		x += swarm.speedX[i];
		if (Ground.isBlocked(x, y, z + swarm.speedZ[i] + Math.copySign(size, swarm.speedZ[i]))) {
			swarm.speedZ[i] *= -0.4F;
		}
		z += swarm.speedZ[i];
		if (swarm.speedY[i] < 0 && Ground.isBlocked(x, y + swarm.speedY[i] - size, z)) {
			y = Math.max(y + swarm.speedY[i], Ground.top + size);
			if (y > swarm.y[i] + size) {
				// Somebody has put a block there
				y = swarm.y[i];
			}
			boolean isSlow = swarm.speedY[i] > -0.09F;
			swarm.speedY[i] *= -0.38F;
			swarm.speedX[i] *= 0.62F;
			swarm.speedZ[i] *= 0.62F;
			swarm.b[i] *= 0.5F;
			if (isSlow) {
				lieDown(swarm, i);
			}
		} else {
			if (swarm.speedY[i] > 0 && Ground.isBlocked(x, y + swarm.speedY[i] + size, z)) {
				swarm.speedY[i] = 0;
			}
			y += swarm.speedY[i];
		}
		swarm.x[i] = x;
		swarm.y[i] = y;
		swarm.z[i] = z;
	}

	private static void lieDown(Swarm swarm, int i) {
		swarm.state[i] = 1;
		swarm.speed(i, 0, 0, 0);
		// On the nearest side
		swarm.pitch[i] = Math.round(swarm.pitch[i] * 4) / 4F;
		swarm.roll[i] = Math.round(swarm.roll[i] * 4) / 4F;
		swarm.life[i] = Math.min(swarm.life[i], swarm.age[i] + REST + SHRINK + Chance.below(16));
	}

	/**
	 * A block has been broken.
	 *
	 * @return false if the game has to show it
	 */
	public static boolean burst(BlockPos pos, BlockState state) {
		var settings = Settings.get();
		if (settings.blockPieces == 0 || !settings.brokenBlocks || !settings.anyParticles || !Effects.isRunning() || state.isAir()
				|| !state.shouldSpawnTerrainParticles()) {
			return false;
		}
		var here = Effects.HERE;
		if (!here.isInReach(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5)) {
			return true;
		}
		Ground.level = here.level;
		var sprite = Paint.sprite(state);
		// Minecraft does not tint its own particles of grass blocks either, their texture is dirt
		int color = state.is(Blocks.GRASS_BLOCK) ? 0xFFFFFF : Paint.tint(state, here.level, pos);
		float share = Math.min(1, here.amount) * settings.blockPieces / 100;
		state.getShape(here.level, pos).forAllBoxes((fromX, fromY, fromZ, toX, toY, toZ) -> {
			int countX = Math.max(1, (int) Math.round((toX - fromX) * ALONG));
			int countY = Math.max(1, (int) Math.round((toY - fromY) * ALONG));
			int countZ = Math.max(1, (int) Math.round((toZ - fromZ) * ALONG));
			for (int i = 0; i < countX * countY * countZ; i++) {
				for (int times = Chance.times(share); times > 0; times--) {
					double partX = fromX + (toX - fromX) * (i % countX + Chance.share()) / countX;
					double partY = fromY + (toY - fromY) * (i / countX % countY + Chance.share()) / countY;
					double partZ = fromZ + (toZ - fromZ) * (i / countX / countY + Chance.share()) / countZ;
					int piece = add(Effects.PIECES, pos.getX() + partX, pos.getY() + partY, pos.getZ() + partZ, (float) partX - 0.5F,
							(float) partY - 0.5F, (float) partZ - 0.5F, Chance.between(0.04F, 0.085F));
					if (piece >= 0) {
						Effects.PIECES.sprite[piece] = part(sprite);
						Effects.PIECES.color[piece] = color;
					}
				}
			}
		});
		return true;
	}

	/** @return a square of a few pixels, on the grid of the texture */
	private static long part(TextureAtlasSprite sprite) {
		int width = sprite.contents().width();
		int height = sprite.contents().height();
		int size = Math.max(1, Math.min(width, height) * PIXELS / 16);
		float left = (float) Chance.below(Math.max(1, width - size + 1)) / width;
		float top = (float) Chance.below(Math.max(1, height - size + 1)) / height;
		float right = left + (float) size / width;
		float bottom = top + (float) size / height;
		// A little inside, so that the texture next to it never shows
		float edge = 0.02F * size / width;
		return Sprite.pack(sprite.getU(left + edge), sprite.getV(top + edge), sprite.getU(right - edge), sprite.getV(bottom - edge));
	}

	/** @param outX and the others lead away from the middle */
	private static int add(Swarm swarm, double x, double y, double z, float outX, float outY, float outZ, float size) {
		int i = swarm.add(PIECE, 60 + Chance.below(30), x, y, z);
		if (i < 0) {
			return -1;
		}
		swarm.size(i, size, size);
		swarm.speed(i, outX * 0.16F + Chance.around(0.04F), outY * 0.14F + Chance.between(0.04F, 0.17F),
				outZ * 0.16F + Chance.around(0.04F));
		swarm.turn(i, Chance.share(), 0.25F * Chance.below(4), 0.25F * Chance.below(4));
		swarm.a[i] = size;
		swarm.b[i] = Chance.around(0.05F);
		swarm.alpha[i] = swarm.oldAlpha[i] = 1;
		if (Ground.look(swarm, i) == Ground.FULL) {
			// Inside of the block that is there already, or was until now
			swarm.light[i] = Ground.light(x, y + 1, z);
		}
		return i;
	}

	/**
	 * A mob is gone.
	 *
	 * @return false if the game has to show it
	 */
	public static boolean fallApart(LivingEntity mob) {
		var settings = Settings.get();
		if (!settings.mobPieces || !settings.anyParticles || !Effects.isRunning() || !mob.level().isClientSide || mob.isInvisible()) {
			return false;
		}
		var here = Effects.HERE;
		if (!here.isInReach(mob.getX(), mob.getY(), mob.getZ())) {
			return true;
		}
		Ground.level = here.level;
		var colors = colors(mob);
		float width = mob.getBbWidth();
		float height = mob.getBbHeight();
		// It lies on its side by then
		float length = Math.min(3, height);
		float angle = (mob.yBodyRot + 90) * Mth.DEG_TO_RAD;
		float alongX = Mth.cos(angle);
		float alongZ = Mth.sin(angle);
		int count = (int) (Math.clamp(16 + 34 * width * width * height, 16, 130) * Math.min(1, here.amount));
		for (int n = 0; n < count; n++) {
			float along = Chance.around(0.5F) * length;
			float across = Chance.around(0.5F) * width * 0.8F;
			float up = Chance.share() * width * 0.8F;
			float outX = alongX * along - alongZ * across;
			float outZ = alongZ * along + alongX * across;
			int i = add(Effects.PLAIN_PIECES, mob.getX() + outX, mob.getY() + 0.05 + up, mob.getZ() + outZ, outX * 0.5F, up - 0.3F,
					outZ * 0.5F, Chance.between(0.035F, 0.085F) * Math.clamp(width, 0.7F, 1.6F));
			if (i < 0) {
				return true;
			}
			Effects.PLAIN_PIECES.color[i] = colors[Chance.below(colors.length)];
		}
		return true;
	}

	private static int[] colors(LivingEntity mob) {
		var texture = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(mob).getTextureLocation(mob);
		return texture == null ? UNKNOWN : COLORS.computeIfAbsent(texture, Pieces::read);
	}

	/** Asks the graphics card, because skins and the textures of some mods are nowhere else. */
	private static int[] read(ResourceLocation texture) {
		RenderSystem.activeTexture(GL13C.GL_TEXTURE0);
		RenderSystem.bindTexture(Minecraft.getInstance().getTextureManager().getTexture(texture).getId());
		int width = GlStateManager._getTexLevelParameter(GL11C.GL_TEXTURE_2D, 0, GL11C.GL_TEXTURE_WIDTH);
		int height = GlStateManager._getTexLevelParameter(GL11C.GL_TEXTURE_2D, 0, GL11C.GL_TEXTURE_HEIGHT);
		if (width <= 0 || height <= 0 || width * height > LARGEST_TEXTURE) {
			return UNKNOWN;
		}
		try (var image = new NativeImage(width, height, false)) {
			image.downloadTexture(0, false);
			return Paint.pick(image, width, height, 4 * Paint.SHADES);
		}
	}

	/** Other resource packs, or another world with other skins. */
	static void forget() {
		COLORS.clear();
	}
}
