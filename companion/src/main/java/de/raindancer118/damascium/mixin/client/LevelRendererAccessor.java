package de.raindancer118.damascium.mixin.client;

import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.culling.Frustum;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** What the camera sees. */
@Mixin(LevelRenderer.class)
public interface LevelRendererAccessor {
	@Accessor("capturedFrustum")
	Frustum damascium$capturedFrustum();

	@Accessor("cullingFrustum")
	Frustum damascium$cullingFrustum();
}
