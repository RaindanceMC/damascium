package de.raindancer118.damascium.mixin.quality;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.helpers.ChatLines;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.util.FormattedCharSequence;
import org.joml.Matrix3x2f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The chat keeps more lines, moves softly and says when each of them came, see {@link ChatLines}. */
@Mixin(ChatComponent.class)
abstract class ChatComponentMixin {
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

	/** Whoever reads older lines keeps them where they are, Minecraft takes care of that. */
	@ModifyExpressionValue(
			method = "addMessageToDisplayQueue",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/multiplayer/chat/GuiMessage;splitLines(Lnet/minecraft/client/gui/Font;I)Ljava/util/List;"))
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
	private static GuiMessage damascium$keepTime(GuiMessage marker, @Local(argsOnly = true) GuiMessage deleted) {
		((ChatLines.Dated) (Object) marker).damascium$setTime(((ChatLines.Dated) (Object) deleted).damascium$time());
		return marker;
	}

	@ModifyArg(
			method = "extractRenderState(Lnet/minecraft/client/gui/components/ChatComponent$ChatGraphicsAccess;IILnet/minecraft/client/gui/components/ChatComponent$DisplayMode;)V",
			at = @At(
					value = "INVOKE",
					ordinal = 0,
					target = "Lnet/minecraft/client/gui/components/ChatComponent$ChatGraphicsAccess;updatePose(Ljava/util/function/Consumer;)V"))
	private Consumer<Matrix3x2f> damascium$slide(Consumer<Matrix3x2f> usual) {
		float lower = ChatLines.next();
		return lower == 0 ? usual : usual.andThen(pose -> pose.translate(0, lower * getLineHeight()));
	}

	/** For the text of a line and what is behind it. */
	@ModifyExpressionValue(
			method = "forEachLine",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/gui/components/ChatComponent$AlphaCalculator;calculate(Lnet/minecraft/client/multiplayer/chat/GuiMessage$Line;)F"))
	private float damascium$appear(float opacity, @Local(ordinal = 3) int index) {
		return ChatLines.isMoving() ? opacity * (float) ChatLines.opacity(index) : opacity;
	}
}
