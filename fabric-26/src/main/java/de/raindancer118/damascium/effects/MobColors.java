package de.raindancer118.damascium.effects;

import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.LivingEntity;
import org.slf4j.LoggerFactory;

/** The colors that mobs have, from their textures. */
public final class MobColors {
	private static final int COUNT = 4 * Paint.SHADES;
	private static final int[] UNKNOWN = {0xD8D8D8};

	private static final Map<Identifier, int[]> COLORS = new HashMap<>();
	/** Those that come from the internet are in no resource pack. */
	private static final Map<Identifier, int[]> SKINS = new ConcurrentHashMap<>();

	private MobColors() {}

	static int[] of(LivingEntity mob) {
		var texture = texture(Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(mob), mob);
		if (texture == null) {
			return UNKNOWN;
		}
		var skin = SKINS.get(texture);
		return skin == null ? COLORS.computeIfAbsent(texture, MobColors::read) : skin;
	}

	@SuppressWarnings("unchecked")
	private static <S extends EntityRenderState> Identifier texture(EntityRenderer<? super LivingEntity, S> renderer, LivingEntity mob) {
		return renderer instanceof LivingEntityRenderer<?, ?, ?> living
				? ((LivingEntityRenderer<?, LivingEntityRenderState, ?>) living)
						.getTextureLocation((LivingEntityRenderState) renderer.createRenderState(mob, 1))
				: null;
	}

	private static int[] read(Identifier texture) {
		var file = Minecraft.getInstance().getResourceManager().getResource(texture);
		if (file.isEmpty()) {
			return UNKNOWN;
		}
		try (var stream = file.get().open(); var image = NativeImage.read(stream)) {
			return Paint.pick(image, image.getWidth(), image.getHeight(), COUNT);
		} catch (IOException broken) {
			LoggerFactory.getLogger("Damascium").warn("Cannot read {}", texture, broken);
			return UNKNOWN;
		}
	}

	/** Somebody's skin has arrived. */
	public static void learn(Identifier texture, NativeImage image) {
		SKINS.put(texture, Paint.pick(image, image.getWidth(), image.getHeight(), COUNT));
	}

	/** Other resource packs. */
	static void forget() {
		COLORS.clear();
	}
}
