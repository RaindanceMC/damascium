package de.raindancer118.damascium.mixin.ui;

import de.raindancer118.damascium.ui.Keys;
import java.util.Map;
import net.minecraft.client.resources.language.ClientLanguage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(ClientLanguage.class)
abstract class ClientLanguageMixin {
	@ModifyArg(
			method = "loadFrom",
			at = @At(
					value = "INVOKE",
					target = "Lcom/google/common/collect/ImmutableMap;copyOf(Ljava/util/Map;)Lcom/google/common/collect/ImmutableMap;",
					ordinal = 0,
					remap = false))
	private static Map<String, String> damascium$nameKeys(Map<String, String> texts) {
		Keys.name(texts);
		return texts;
	}
}
