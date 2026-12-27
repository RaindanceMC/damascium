package de.raindancer118.damascium.mixin.report;

import de.raindancer118.damascium.report.OwnReport;
import net.minecraft.SystemReport;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MinecraftServer.class)
abstract class MinecraftServerMixin {
	@Inject(method = "fillSystemReport", at = @At("HEAD"))
	private void damascium$tell(SystemReport report, CallbackInfoReturnable<SystemReport> result) {
		OwnReport.add(report);
	}
}
