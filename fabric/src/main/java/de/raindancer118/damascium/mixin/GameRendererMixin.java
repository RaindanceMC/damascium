package de.raindancer118.damascium.mixin;

import de.raindancer118.damascium.engine.ReplacedShaders;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceProvider;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Looks through the resource packs for shaders that replace Minecraft's, whenever those are loaded. */
@Mixin(GameRenderer.class)
abstract class GameRendererMixin {
	@Shadow
	@Final
	Minecraft minecraft;

	/** Afterwards Minecraft starts over with the terrain anyway. */
	@Inject(method = "reloadShaders", at = @At("HEAD"))
	private void damascium$look(ResourceProvider resources, CallbackInfo ci) {
		var minecrafts = minecraft.getVanillaPackResources();
		ReplacedShaders.look(resources, file -> minecrafts.getResource(PackType.CLIENT_RESOURCES, file));
	}
}
