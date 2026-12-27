package de.raindancer118.damascium.mixin.report;

import de.raindancer118.damascium.report.OwnReport;
import net.minecraft.CrashReport;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.resources.language.LanguageManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
abstract class MinecraftMixin {
	/** Every report passes here, also those from before there is a game. */
	@Inject(
			method = "fillReport(Lnet/minecraft/client/Minecraft;Lnet/minecraft/client/resources/language/LanguageManager;Ljava/lang/String;Lnet/minecraft/client/Options;Lnet/minecraft/CrashReport;)V",
			at = @At("HEAD"))
	private static void damascium$tell(Minecraft game, LanguageManager languages, String version, Options options, CrashReport report,
			CallbackInfo info) {
		OwnReport.add(report.getSystemReport());
		OwnReport.addPicture(report.getSystemReport());
	}
}
