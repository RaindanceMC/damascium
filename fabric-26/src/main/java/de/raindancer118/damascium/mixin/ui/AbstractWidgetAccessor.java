package de.raindancer118.damascium.mixin.ui;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Gives {@code TitleView} what a widget of {@link AbstractWidget} otherwise only does when it draws itself. */
@Mixin(AbstractWidget.class)
public interface AbstractWidgetAccessor {
	@Accessor("isHovered")
	void damascium$setHovered(boolean hovered);

	@Invoker("extractTooltipForNextRenderPass")
	void damascium$showTooltip(GuiGraphicsExtractor graphics);
}
