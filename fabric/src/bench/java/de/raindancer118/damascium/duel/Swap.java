package de.raindancer118.damascium.duel;

import de.raindancer118.damascium.shading.Shading;
import java.util.Deque;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;

/**
 * -Dduel.swap=3 turns the shader pack off and on again that many times: how long until the picture is complete, and how long the longest
 * frame until then.
 * With -Dduel.swap.packs=true the resource packs are loaded again at the same time, as if a server had sent one.
 */
final class Swap {
	static final int TIMES = Integer.getInteger("duel.swap", 0);
	private static final boolean PACKS = Boolean.getBoolean("duel.swap.packs");
	private static final int FRAMES_LATER = 3;

	private static CompletableFuture<Void> packs;
	private static int frames;

	private Swap() {}

	static void plan(Deque<Runnable> steps) {
		for (int time = 0; time < 2 * TIMES; time++) {
			boolean on = time % 2 == 1;
			steps.add(() -> {
				packs = null;
				frames = 0;
				Duel.await(() -> isOn() == on && arePacksLoaded());
				turn(on);
			});
			steps.add(() -> System.out.printf("DUEL swap %-3s %s%n", on ? "on" : "off", Duel.awaited()));
		}
	}

	private static boolean arePacksLoaded() {
		if (PACKS && ++frames == FRAMES_LATER) {
			packs = Minecraft.getInstance().reloadResourcePacks();
		}
		return !PACKS || packs != null && packs.isDone();
	}

	private static void turn(boolean on) {
		if (Loader.isLoaded("iris")) {
			try {
				var config = iris().getClass().getMethod("getConfig").invoke(iris());
				Class.forName("net.irisshaders.iris.api.v0.IrisApiConfig").getMethod("setShadersEnabledAndApply", boolean.class)
						.invoke(config, on);
			} catch (ReflectiveOperationException changed) {
				throw new IllegalStateException(changed);
			}
		} else {
			Shading.select(on ? "pack.zip" : "");
		}
	}

	private static boolean isOn() {
		if (!Loader.isLoaded("iris")) {
			return Shading.isOn();
		}
		try {
			return (boolean) Class.forName("net.irisshaders.iris.api.v0.IrisApi").getMethod("isShaderPackInUse").invoke(iris());
		} catch (ReflectiveOperationException changed) {
			throw new IllegalStateException(changed);
		}
	}

	private static Object iris() throws ReflectiveOperationException {
		return Class.forName("net.irisshaders.iris.api.v0.IrisApi").getMethod("getInstance").invoke(null);
	}
}
