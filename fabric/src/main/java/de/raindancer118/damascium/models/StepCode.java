package de.raindancer118.damascium.models;

import net.minecraft.client.model.geom.ModelPart;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.commons.CodeSizeEvaluator;

/**
 * One method of the class that {@link Weaver} makes. It is static and gets the parameters of {@link Motion#run}. Numbers are doubles in
 * there, and truths are integers, 0 or 1. In arrays both are doubles.
 */
final class StepCode implements Opcodes {
	static final String PARAMETERS = "([L" + Type.getInternalName(ModelPart.class) + ";[F[D[D[D[D)V";
	static final int PARAMETER_COUNT = 6;
	// The parameters, by the local variable they are in
	static final int PARTS = 0;
	static final int WRITTEN = 1;
	static final int MEMORY = 2;
	static final int SHARED = 3;
	static final int AROUND = 4;
	static final int SCRATCH = 5;
	/** In bytes. Java never compiles methods above 8000, and stops looking into the functions they call long before. */
	private static final int LARGEST = Integer.getInteger("damascium.models.method", 2500);

	final MethodVisitor code;
	private int nextLocal = PARAMETER_COUNT;

	/** @param code what gets the instructions, a {@link CodeSizeEvaluator} only counts them */
	StepCode(MethodVisitor code) {
		this.code = code;
		code.visitCode();
	}

	/** Whether the next step belongs into another method. Only for one that counts. */
	boolean isFull() {
		return ((CodeSizeEvaluator) code).getMaxSize() > LARGEST;
	}

	void end() {
		code.visitInsn(RETURN);
		code.visitMaxs(0, 0);
		code.visitEnd();
	}

	void push(int number) {
		if (number <= 5) {
			code.visitInsn(ICONST_0 + number);
		} else if (number <= Byte.MAX_VALUE) {
			code.visitIntInsn(BIPUSH, number);
		} else {
			code.visitIntInsn(SIPUSH, number);
		}
	}

	void push(double number) {
		if (number == 0 || number == 1) {
			code.visitInsn(number == 0 ? DCONST_0 : DCONST_1);
		} else {
			code.visitLdcInsn(number);
		}
	}

	void push(boolean truth) {
		push(truth ? 1 : 0);
	}

	void pop(boolean isTruth) {
		code.visitInsn(isTruth ? POP : POP2);
	}

	/** Loads a value from one of the arrays of doubles. */
	void loadElement(int array, int index, boolean isTruth) {
		code.visitVarInsn(ALOAD, array);
		push(index);
		code.visitInsn(DALOAD);
		if (isTruth) {
			code.visitInsn(D2I);
		}
	}

	/** @param local the variable with the value */
	void storeElement(int array, int index, int local, boolean isTruth) {
		code.visitVarInsn(ALOAD, array);
		push(index);
		loadLocal(local, isTruth);
		if (isTruth) {
			code.visitInsn(I2D);
		}
		code.visitInsn(DASTORE);
	}

	void loadLocal(int local, boolean isTruth) {
		code.visitVarInsn(isTruth ? ILOAD : DLOAD, local);
	}

	/** @return the new variable that takes the value from the stack */
	int storeLocal(boolean isTruth) {
		int local = nextLocal;
		nextLocal += isTruth ? 1 : 2;
		code.visitVarInsn(isTruth ? ISTORE : DSTORE, local);
		return local;
	}

	/** @return the new variable that takes the float from the stack */
	int storeFloat() {
		int local = nextLocal++;
		code.visitVarInsn(FSTORE, local);
		return local;
	}

	/** @return a new variable with the value, which stays on the stack as well */
	int copyLocal(boolean isTruth) {
		code.visitInsn(isTruth ? DUP : DUP2);
		return storeLocal(isTruth);
	}

	void call(String owner, String method, String descriptor) {
		code.visitMethodInsn(INVOKESTATIC, owner, method, descriptor, false);
	}
}
