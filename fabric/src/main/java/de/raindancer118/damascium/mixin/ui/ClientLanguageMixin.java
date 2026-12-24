package de.raindancer118.damascium.mixin.ui;

import de.raindancer118.damascium.ui.Keys;
import java.util.Map;
import net.minecraft.client.resources.language.ClientLanguage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Adds the names of our keys to the texts of {@link ClientLanguage}, which does not read language files of mods by itself. */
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
		Keys.addNames(texts);
		return texts;
	}
}
