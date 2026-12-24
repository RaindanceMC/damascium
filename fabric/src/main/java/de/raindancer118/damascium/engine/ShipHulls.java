package de.raindancer118.damascium.engine;

import de.raindancer118.damascium.mixin.ShaderInstanceAccessor;
import de.raindancer118.damascium.platform.Platform;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.Map;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.AbstractTexture;
import org.slf4j.LoggerFactory;

/**
 * Sable, with which Create Aeronautics moves ships, keeps the sea out of their hulls. It draws where they begin and where they end
 * and tells Minecraft's shader for water, so that one is asked for it.
 */
final class ShipHulls {
	private static final String BEGIN = "SableCloseSampler";
	private static final String END = "SableFarSampler";
	/** Takes a shader. null without Sable. */
	private static final MethodHandle TELL = Platform.isLoaded("sable") ? find() : null;

	/** Two textures. Water between them is not there. */
	record Depths(int begin, int end) {}

	private ShipHulls() {}

	private static MethodHandle find() {
		try {
			var lookup = MethodHandles.publicLookup();
			var type = Class.forName("dev.ryanhcode.sable.render.water_occlusion.WaterOcclusionRenderer");
			var renderer = Class.forName("dev.ryanhcode.sable.SableClient").getField("WATER_OCCLUSION_RENDERER").get(null);
			return lookup.findVirtual(type, "setupTranslucentShader", MethodType.methodType(void.class, ShaderInstance.class))
					.bindTo(renderer);
		} catch (ReflectiveOperationException | NullPointerException other) {
			LoggerFactory.getLogger("Damascium").warn("This Sable is unknown, there may be water inside of ships", other);
			return null;
		}
	}

	/** @return null where no ship keeps water out */
	static Depths now() {
		var shader = TELL == null ? null : GameRenderer.getRendertypeTranslucentShader();
		return shader == null ? null : told(((ShaderInstanceAccessor) shader).damascium$samplers(), () -> tell(shader));
	}

	private static void tell(ShaderInstance shader) {
		try {
			TELL.invokeExact(shader);
		} catch (RuntimeException | Error failure) {
			throw failure;
		} catch (Throwable impossible) {
			throw new IllegalStateException(impossible);
		}
	}

	static Depths told(Map<String, Object> samplers, Runnable tell) {
		// Without ships it says nothing at all, what is there would be from before
		samplers.put(BEGIN, null);
		tell.run();
		return samplers.get(BEGIN) instanceof AbstractTexture begin && samplers.get(END) instanceof AbstractTexture end
				? new Depths(begin.getId(), end.getId())
				: null;
	}
}
