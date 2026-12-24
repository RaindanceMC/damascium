package de.raindancer118.damascium.mixin.preview;

import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(GameRenderer.class)
public interface GameRendererAccessor {
	@Accessor("fov")
	float damascium$fov();

	@Accessor("fov")
	void damascium$fov(float fov);

	@Accessor("oldFov")
	float damascium$oldFov();

	@Accessor("oldFov")
	void damascium$oldFov(float fov);

	@Accessor("renderBlockOutline")
	boolean damascium$drawsOutline();
}
