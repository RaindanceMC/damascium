package de.raindancer118.damascium.mixin.preview;

import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The height of the eyes, which belongs to the player and is put back after the preview was drawn. */
@Mixin(Camera.class)
public interface CameraAccessor {
	@Accessor("eyeHeight")
	float damascium$eyeHeight();

	@Accessor("eyeHeight")
	void damascium$eyeHeight(float height);

	@Accessor("eyeHeightOld")
	float damascium$eyeHeightOld();

	@Accessor("eyeHeightOld")
	void damascium$eyeHeightOld(float height);
}
