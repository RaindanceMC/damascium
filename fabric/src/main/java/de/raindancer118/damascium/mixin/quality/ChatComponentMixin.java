package de.raindancer118.damascium.mixin.quality;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.helpers.ChatLines;
import java.util.List;
import net.minecraft.client.GuiMessage;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The chat keeps more lines, moves softly and says when each of them came, see {@link ChatLines}. */
@Mixin(ChatComponent.class)
abstract class ChatComponentMixin {
	@Shadow
	@Final
	private List<GuiMessage.Line> trimmedMessages;
	@Shadow
	private int chatScrollbarPos;

	@Shadow
	private int getLineHeight() {
		throw new AssertionError();
	}

	@ModifyExpressionValue(
			method = {"addMessageToDisplayQueue", "addMessageToQueue"},
			at = @At(value = "CONSTANT", args = "intValue=100"))
	private int damascium$history(int usual) {
		return Math.max(usual, Settings.get().chatHistory);
	}

	@ModifyArg(
			method = "addMessageToDisplayQueue",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/gui/components/ComponentRenderUtils;wrapComponents(Lnet/minecraft/network/chat/FormattedText;ILnet/minecraft/client/gui/Font;)Ljava/util/List;"),
			index = 0)
	private FormattedText damascium$time(FormattedText text, @Local(argsOnly = true) GuiMessage message) {
		return ChatLines.dated(text, message);
	}

	/** Whoever reads older lines keeps them where they are, Minecraft takes care of that. */
	@ModifyExpressionValue(
			method = "addMessageToDisplayQueue",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/gui/components/ComponentRenderUtils;wrapComponents(Lnet/minecraft/network/chat/FormattedText;ILnet/minecraft/client/gui/Font;)Ljava/util/List;"))
	private List<FormattedCharSequence> damascium$push(List<FormattedCharSequence> lines) {
		if (chatScrollbarPos == 0) {
			ChatLines.add(lines.size());
		}
		return lines;
	}

	@Inject(method = "refreshTrimmedMessages", at = @At("RETURN"))
	private void damascium$rest(CallbackInfo ci) {
		ChatLines.rest();
	}

	/** Stands for another message, but came when that did. */
	@ModifyReturnValue(method = "createDeletedMarker", at = @At("RETURN"))
	private GuiMessage damascium$keepTime(GuiMessage marker, @Local(argsOnly = true) GuiMessage deleted) {
		((ChatLines.Dated) (Object) marker).damascium$setTime(((ChatLines.Dated) (Object) deleted).damascium$time());
		return marker;
	}

	@ModifyArg(
			method = "render",
			at = @At(value = "INVOKE", ordinal = 0, target = "Lcom/mojang/blaze3d/vertex/PoseStack;translate(FFF)V"),
			index = 1)
	private float damascium$slide(float usual) {
		float lower = ChatLines.next();
		return lower == 0 ? usual : usual + lower * getLineHeight();
	}

	/** @param opacity of a line because of its age, for its text and what is behind it */
	@ModifyVariable(method = "render", at = @At("STORE"), ordinal = 3)
	private double damascium$appear(double opacity, @Local GuiMessage.Line line) {
		if (ChatLines.isMoving()) {
			for (int i = 0; i < trimmedMessages.size() && ChatLines.opacity(i) < 1; i++) {
				if (trimmedMessages.get(i) == line) {
					return opacity * ChatLines.opacity(i);
				}
			}
		}
		return opacity;
	}
}
