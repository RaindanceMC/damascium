package de.raindancer118.damascium.mixin.quality;

import de.raindancer118.damascium.looks.LookSprites;
import de.raindancer118.damascium.looks.BlockLooks;
import java.util.List;
import net.minecraft.client.renderer.texture.atlas.SpriteSource;
import net.minecraft.client.renderer.texture.atlas.SpriteSourceList;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Puts textures for other shapes of blocks beside those of the resource packs, if the settings ask for such shapes. */
@Mixin(SpriteSourceList.class)
abstract class SpriteSourceListMixin {
	@Shadow
	@Final
	private List<SpriteSource> sources;

	@Inject(method = "load", at = @At("RETURN"))
	private static void damascium$addLooks(ResourceManager resources, ResourceLocation atlas,
			CallbackInfoReturnable<SpriteSourceList> info) {
		if (atlas.equals(ResourceLocation.withDefaultNamespace("blocks")) && BlockLooks.needsSprites()) {
			((SpriteSourceListMixin) (Object) info.getReturnValue()).sources.add(new LookSprites());
		}
	}
}
