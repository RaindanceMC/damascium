package de.raindancer118.damascium.mixin.preview;

import com.mojang.blaze3d.resource.CrossFrameResourcePool;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.fog.FogRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/** What a frame needs before and after it, because the preview leaves out the interface. */
@Mixin(GameRenderer.class)
public interface GameRendererAccessor {
	@Accessor("fogRenderer")
	FogRenderer damascium$fog();

	@Accessor("resourcePool")
	CrossFrameResourcePool damascium$pictures();

	/** The field of view grows from nothing to that of the player. */
	@Invoker("tickFov")
	void damascium$focus();
}
