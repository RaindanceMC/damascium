package de.raindancer118.damascium.mixin.quality;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import de.raindancer118.damascium.Settings;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.components.DebugScreenOverlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(DebugScreenOverlay.class)
abstract class DebugScreenOverlayMixin {
	@Unique
	private static final long REFRESH = 250_000_000;

	@Unique
	private List<String> damascium$left = List.of();
	@Unique
	private List<String> damascium$right = List.of();
	@Unique
	private long damascium$leftTime;
	@Unique
	private long damascium$rightTime;

	@WrapMethod(method = "getGameInformation")
	private List<String> damascium$left(Operation<List<String>> read) {
		long now = System.nanoTime();
		if (!Settings.get().calmDebug || now - damascium$leftTime > REFRESH) {
			damascium$left = List.copyOf(read.call());
			damascium$leftTime = now;
		}
		// Minecraft writes more below it
		return new ArrayList<>(damascium$left);
	}

	@WrapMethod(method = "getSystemInformation")
	private List<String> damascium$right(Operation<List<String>> read) {
		long now = System.nanoTime();
		if (!Settings.get().calmDebug || now - damascium$rightTime > REFRESH) {
			damascium$right = List.copyOf(read.call());
			damascium$rightTime = now;
		}
		return new ArrayList<>(damascium$right);
	}
}
