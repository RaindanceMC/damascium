package de.raindancer118.damascium.mixin.start;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import de.raindancer118.damascium.start.GlyphTables;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import net.minecraft.client.gui.font.providers.UnihexProvider;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** Reads equal font files only once, see {@link GlyphTables}. */
@Mixin(UnihexProvider.Definition.class)
abstract class UnihexDefinitionMixin {
	@Shadow
	@Final
	private List<?> sizeOverrides;

	@WrapMethod(method = "loadData")
	private UnihexProvider damascium$readOnce(InputStream file, Operation<UnihexProvider> original) throws IOException {
		return GlyphTables.read(file, sizeOverrides, original::call);
	}
}
