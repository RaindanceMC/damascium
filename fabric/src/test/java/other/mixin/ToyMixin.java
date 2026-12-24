package other.mixin;

import com.llamalad7.mixinextras.expression.Definition;
import com.llamalad7.mixinextras.expression.Expression;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import other.Toy;

@Mixin(Toy.class)
abstract class ToyMixin {
	private static final String SIZE = "Lother/Toy;size()I";

	@WrapOperation(method = {"operation", "betweenOurs"}, at = @At(value = "INVOKE", target = SIZE))
	private int wrap(Toy toy, Operation<Integer> size) {
		return 7;
	}

	@WrapOperation(method = "operationWithLocal", at = @At(value = "INVOKE", target = SIZE))
	private int wrapWithLocal(Toy toy, Operation<Integer> size, @Local(argsOnly = true) int least) {
		return 7;
	}

	@Definition(id = "size", method = SIZE)
	@Expression("this.size()")
	@WrapOperation(method = "operationInExpression", at = @At("MIXINEXTRAS:EXPRESSION"))
	private int wrapExpression(Toy toy, Operation<Integer> size) {
		return 7;
	}

	@ModifyExpressionValue(method = {"value", "lambda$piece$0"}, at = @At(value = "INVOKE", target = SIZE))
	private int value(int size) {
		return 7;
	}

	@ModifyExpressionValue(method = "valueWithLocal", at = @At(value = "INVOKE", target = SIZE))
	private int valueWithLocal(int size, @Local(argsOnly = true) int least) {
		return 7;
	}

	@Definition(id = "size", method = SIZE)
	@Definition(id = "least", local = @Local(type = int.class, argsOnly = true))
	@Expression("this.size() > least")
	@ModifyExpressionValue(method = "comparison", at = @At("MIXINEXTRAS:EXPRESSION"))
	private boolean comparison(boolean isMore) {
		return false;
	}

	@WrapWithCondition(method = "condition", at = @At(value = "INVOKE", target = "Lother/Toy;grow()V"))
	private boolean condition(Toy toy) {
		return false;
	}

	@WrapMethod(method = "wholeMethod")
	private int wholeMethod(int least, Operation<Integer> original) {
		return 7;
	}

	@Inject(method = "injectedWithLocal", at = @At("HEAD"), cancellable = true)
	private void inject(CallbackInfoReturnable<Integer> result, @Local(argsOnly = true) int least) {
		result.setReturnValue(7);
	}

	@Redirect(method = "redirected", at = @At(value = "INVOKE", target = SIZE))
	private int redirect(Toy toy) {
		return 7;
	}

	@Redirect(method = "redirectedWithLocal", at = @At(value = "INVOKE", target = SIZE))
	private int redirectWithLocal(Toy toy, @Local(argsOnly = true) int least) {
		return 7;
	}

	@ModifyArg(method = "argumentWithLocal", at = @At(value = "INVOKE", target = "Ljava/lang/Math;max(II)I"), index = 0)
	private int argument(int size, @Local(argsOnly = true) int least) {
		return 7;
	}

	@ModifyReturnValue(method = "returned", at = @At("RETURN"))
	private int returned(int size) {
		return 7;
	}

	@ModifyConstant(method = "constant", constant = @Constant(intValue = 1))
	private int constant(int one) {
		return 7;
	}

	/** @author another mod @reason to have the last word */
	@Overwrite
	public int overwritten(int least) {
		return 7;
	}

	/** For a version of the game that has more in there. */
	@ModifyExpressionValue(method = "notFound", at = @At(value = "INVOKE", target = "Lother/Toy;older()I"), require = 0)
	private int notFound(int size) {
		return 7;
	}
}
