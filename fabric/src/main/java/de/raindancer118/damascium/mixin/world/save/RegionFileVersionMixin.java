package de.raindancer118.damascium.mixin.world.save;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import de.raindancer118.damascium.world.BufferedOutput;
import java.io.OutputStream;
import net.minecraft.world.level.chunk.storage.RegionFileVersion;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(RegionFileVersion.class)
abstract class RegionFileVersionMixin {
	@ModifyReturnValue(method = "wrap(Ljava/io/OutputStream;)Ljava/io/OutputStream;", at = @At("RETURN"))
	private OutputStream damascium$gather(OutputStream compressed) {
		return new BufferedOutput(compressed);
	}
}
