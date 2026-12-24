package de.raindancer118.damascium.mixin.ui;

import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.WidgetTooltipHolder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Gives {@code TitleView} what a widget of {@link AbstractWidget} otherwise only learns when it draws itself. */
@Mixin(AbstractWidget.class)
public interface AbstractWidgetAccessor {
	@Accessor("isHovered")
	void damascium$setHovered(boolean hovered);

	@Accessor("tooltip")
	WidgetTooltipHolder damascium$tooltip();
}
