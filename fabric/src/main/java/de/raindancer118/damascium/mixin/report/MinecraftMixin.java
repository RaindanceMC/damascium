package de.raindancer118.damascium.mixin.report;

import de.raindancer118.damascium.report.OwnReport;
import net.minecraft.SystemReport;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.resources.language.LanguageManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
abstract class MinecraftMixin {
	/** Every report passes here, also those from before there is a game. */
	@Inject(method = "fillSystemReport", at = @At("HEAD"))
	private static void damascium$tell(SystemReport report, Minecraft game, LanguageManager languages, String version, Options options,
			CallbackInfoReturnable<SystemReport> result) {
		OwnReport.add(report);
		OwnReport.addPicture(report);
	}
}
