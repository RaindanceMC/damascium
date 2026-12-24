package de.raindancer118.damascium.mixin.ui;

import java.util.function.Function;
import net.minecraft.client.OptionInstance;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Gives {@code Option} the function with which an {@link OptionInstance} writes its value. */
@Mixin(OptionInstance.class)
public interface OptionInstanceAccessor<T> {
	@Accessor("toString")
	Function<T, Component> damascium$label();
}
